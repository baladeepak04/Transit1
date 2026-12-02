package org.example.backend;

import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.DispatchRecommendationRequest;
import org.example.backend.dto.DispatchRecommendationResponse;
import org.example.backend.entity.Driver;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.*;
import org.example.backend.repository.*;
import org.example.backend.service.DispatchOptimizerService;
import org.example.backend.service.FleetMetricsHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DispatchOptimizerServiceTest {

    @Mock private VehicleRepository vehicleRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private TripRepository tripRepository;
    @Mock private FuelLogRepository fuelLogRepository;
    @Mock private MaintenanceLogRepository maintenanceLogRepository;

    private DispatchOptimizerService optimizer;

    @BeforeEach
    void setUp() {
        OperationalConfigProperties config = new OperationalConfigProperties();
        FleetMetricsHelper helper = new FleetMetricsHelper(config);
        optimizer = new DispatchOptimizerService(
                vehicleRepository, driverRepository, tripRepository,
                fuelLogRepository, maintenanceLogRepository, helper, config
        );
    }

    @Test
    void recommendsBestEligiblePairAndRejectsIneligibleVehiclesAndDrivers() {
        Vehicle ecoLcv = Vehicle.builder()
                .vehicleId(1L).registrationNumber("KA 01 CNG 1").vehicleName("Dost CNG")
                .vehicleModel("2024").vehicleType("LCV").maximumLoadCapacity(2500.0)
                .currentOdometer(18000.0).acquisitionCost(new BigDecimal("900000"))
                .status(VehicleStatus.AVAILABLE).fuelType("CNG")
                .expectedFuelEfficiencyKmPerL(15.0).serviceIntervalKm(10000.0).lastServiceOdometer(15000.0)
                .build();

        Vehicle heavyTruck = Vehicle.builder()
                .vehicleId(2L).registrationNumber("TN 01 HGV 2").vehicleName("BharatBenz")
                .vehicleModel("2022").vehicleType("HGV").maximumLoadCapacity(10000.0)
                .currentOdometer(85000.0).acquisitionCost(new BigDecimal("2500000"))
                .status(VehicleStatus.AVAILABLE).fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(5.0).serviceIntervalKm(15000.0).lastServiceOdometer(72000.0)
                .build();

        Vehicle smallVan = Vehicle.builder()
                .vehicleId(3L).registrationNumber("TN 09 VAN 3").vehicleName("Mini Van")
                .vehicleModel("2023").vehicleType("LCV").maximumLoadCapacity(1000.0)
                .currentOdometer(12000.0).acquisitionCost(new BigDecimal("600000"))
                .status(VehicleStatus.AVAILABLE).fuelType("DIESEL").build();

        Vehicle inShop = Vehicle.builder()
                .vehicleId(4L).registrationNumber("KL 07 SHOP 4").vehicleName("Furio")
                .vehicleModel("2022").vehicleType("MCV").maximumLoadCapacity(4500.0)
                .currentOdometer(50000.0).acquisitionCost(new BigDecimal("1700000"))
                .status(VehicleStatus.IN_SHOP).fuelType("DIESEL").build();

        Vehicle onTrip = Vehicle.builder()
                .vehicleId(5L).registrationNumber("TN 66 TRIP 5").vehicleName("Prima")
                .vehicleModel("2023").vehicleType("HGV").maximumLoadCapacity(14000.0)
                .currentOdometer(60000.0).acquisitionCost(new BigDecimal("3200000"))
                .status(VehicleStatus.ON_TRIP).fuelType("DIESEL").build();

        Driver safeDriver = Driver.builder()
                .driverId(10L).name("Karthik").licenseNumber("L-10").licenseCategory("HGV")
                .licenseExpiryDate(LocalDate.now().plusYears(1)).contactNumber("9876543210")
                .safetyScore(95).status(DriverStatus.AVAILABLE).build();

        Driver expiredDriver = Driver.builder()
                .driverId(11L).name("Expired Sam").licenseNumber("L-11").licenseCategory("LCV")
                .licenseExpiryDate(LocalDate.now().minusDays(5)).contactNumber("9876543211")
                .safetyScore(88).status(DriverStatus.AVAILABLE).build();

        Driver busyDriver = Driver.builder()
                .driverId(12L).name("Busy Raj").licenseNumber("L-12").licenseCategory("HGV")
                .licenseExpiryDate(LocalDate.now().plusYears(1)).contactNumber("9876543212")
                .safetyScore(90).status(DriverStatus.ON_TRIP).build();

        when(vehicleRepository.findAll()).thenReturn(List.of(ecoLcv, heavyTruck, smallVan, inShop, onTrip));
        when(driverRepository.findAll()).thenReturn(List.of(safeDriver, expiredDriver, busyDriver));
        when(fuelLogRepository.findByVehicle(any())).thenReturn(List.of());
        when(maintenanceLogRepository.findByVehicle(any())).thenReturn(List.of());
        when(tripRepository.existsByVehicleVehicleIdAndStatus(any(), eq(TripStatus.DISPATCHED))).thenReturn(false);
        when(tripRepository.existsByDriverDriverIdAndStatus(any(), eq(TripStatus.DISPATCHED))).thenReturn(false);
        when(maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(any(), eq(MaintenanceStatus.ACTIVE))).thenReturn(false);

        DispatchRecommendationRequest req = new DispatchRecommendationRequest(
                "Coimbatore", "Chennai", 2000.0, 500.0, new BigDecimal("28000"),
                LocalDateTime.now().plusDays(1), OptimizationObjective.HIGHEST_PROFIT, 100.0, null
        );

        DispatchRecommendationResponse res = optimizer.recommend(req);

        assertEquals(2, res.eligibleCombinationsCount());
        assertNotNull(res.bestRecommendation());
        assertEquals(ecoLcv.getVehicleId(), res.bestRecommendation().vehicleId());
        assertEquals(safeDriver.getDriverId(), res.bestRecommendation().driverId());
        assertEquals(3, res.rejectedVehicles().size());
        assertEquals(2, res.rejectedDrivers().size());
        assertTrue(res.bestRecommendation().expectedProfit().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void returnsEmptyRecommendationsAndMissingFuelFallbackWhenNoVehiclesEligible() {
        Vehicle tiny = Vehicle.builder()
                .vehicleId(1L).registrationNumber("TN 01 TINY").vehicleName("Mini")
                .vehicleModel("2024").vehicleType("LCV").maximumLoadCapacity(500.0)
                .currentOdometer(1000.0).acquisitionCost(new BigDecimal("500000"))
                .status(VehicleStatus.AVAILABLE).build();

        when(vehicleRepository.findAll()).thenReturn(List.of(tiny));
        when(driverRepository.findAll()).thenReturn(List.of());

        DispatchRecommendationResponse res = optimizer.recommend(new DispatchRecommendationRequest(
                "Coimbatore", "Salem", 3000.0, 160.0, BigDecimal.ZERO,
                null, OptimizationObjective.BALANCED, null, null
        ));

        assertEquals(0, res.eligibleCombinationsCount());
        assertNull(res.bestRecommendation());
        assertEquals(1, res.rejectedVehicles().size());
        assertTrue(res.rejectedVehicles().get(0).reasons().get(0).contains("Insufficient vehicle capacity"));
        assertFalse(res.operationalWarnings().isEmpty());
    }

    @Test
    void handlesMissingExpectedFuelEfficiencyUsingTypeBaseline() {
        Vehicle noEff = Vehicle.builder()
                .vehicleId(1L).registrationNumber("TN 09 BASE").vehicleName("Eicher")
                .vehicleModel("2023").vehicleType("LCV").maximumLoadCapacity(3000.0)
                .currentOdometer(15000.0).acquisitionCost(new BigDecimal("1200000"))
                .status(VehicleStatus.AVAILABLE).fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(null).build();

        Driver drv = Driver.builder()
                .driverId(1L).name("Suresh").licenseNumber("L-1").licenseCategory("LCV")
                .licenseExpiryDate(LocalDate.now().plusMonths(6)).contactNumber("9876543210")
                .safetyScore(90).status(DriverStatus.AVAILABLE).build();

        when(vehicleRepository.findAll()).thenReturn(List.of(noEff));
        when(driverRepository.findAll()).thenReturn(List.of(drv));
        when(fuelLogRepository.findByVehicle(any())).thenReturn(List.of());
        when(maintenanceLogRepository.findByVehicle(any())).thenReturn(List.of());

        DispatchRecommendationResponse res = optimizer.recommend(new DispatchRecommendationRequest(
                "Coimbatore", "Salem", 1800.0, 160.0, BigDecimal.ZERO,
                null, OptimizationObjective.LOWEST_COST, 100.0, null
        ));

        assertEquals(1, res.eligibleCombinationsCount());
        assertEquals("TYPE_BASELINE", res.bestRecommendation().efficiencySource());
        assertTrue(res.bestRecommendation().effectiveKmPerLiter() > 0);
        assertFalse(res.operationalWarnings().isEmpty()); // zero revenue triggers loss warning
    }
}

