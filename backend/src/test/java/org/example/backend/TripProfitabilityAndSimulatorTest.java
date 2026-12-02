package org.example.backend;

import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.ProfitabilityDtos.TripProfitabilityDto;
import org.example.backend.dto.SimulatorDtos.ScenarioInput;
import org.example.backend.dto.SimulatorDtos.SimulationComparisonResponse;
import org.example.backend.dto.SimulatorDtos.SimulationRequest;
import org.example.backend.entity.*;
import org.example.backend.enums.ExpenseType;
import org.example.backend.enums.TripStatus;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.*;
import org.example.backend.service.FleetMetricsHelper;
import org.example.backend.service.TripProfitabilityService;
import org.example.backend.service.TripSimulatorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripProfitabilityAndSimulatorTest {

    @Mock private TripRepository tripRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private FuelLogRepository fuelLogRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private MaintenanceLogRepository maintenanceLogRepository;

    private TripProfitabilityService profitabilityService;
    private TripSimulatorService simulatorService;

    @BeforeEach
    void setUp() {
        OperationalConfigProperties config = new OperationalConfigProperties();
        FleetMetricsHelper helper = new FleetMetricsHelper(config);
        profitabilityService = new TripProfitabilityService(
                tripRepository, vehicleRepository, fuelLogRepository,
                expenseRepository, maintenanceLogRepository, helper, config
        );
        simulatorService = new TripSimulatorService(vehicleRepository, fuelLogRepository, helper);
    }

    @Test
    void calculatesActualTripProfitabilityWithoutDoubleCounting() {
        Vehicle v = Vehicle.builder()
                .vehicleId(1L).registrationNumber("TN 38 CX 9012").vehicleName("Eicher Pro")
                .vehicleModel("2023").vehicleType("LCV").maximumLoadCapacity(3200.0)
                .currentOdometer(48900.0).acquisitionCost(new BigDecimal("1450000"))
                .status(VehicleStatus.AVAILABLE).fuelType("DIESEL").expectedFuelEfficiencyKmPerL(11.0).build();
        Driver d = Driver.builder().driverId(1L).name("Karthik").build();
        Trip trip = Trip.builder()
                .tripId(100L).source("Coimbatore").destination("Chennai")
                .cargoWeight(2400.0).plannedDistance(500.0).actualDistance(500.0)
                .revenue(new BigDecimal("25000.00")).status(TripStatus.COMPLETED)
                .estimatedTotalCost(new BigDecimal("7000.00"))
                .vehicle(v).driver(d).build();

        FuelLog fl = FuelLog.builder().fuelLogId(1L).vehicle(v).trip(trip)
                .liters(45.0).cost(new BigDecimal("4500.00")).fuelDate(LocalDate.now()).odometerReading(48900.0).build();
        Expense toll = Expense.builder().expenseId(1L).vehicle(v).trip(trip)
                .expenseType(ExpenseType.TOLL).amount(new BigDecimal("900.00")).expenseDate(LocalDate.now()).build();
        Expense driverExp = Expense.builder().expenseId(2L).vehicle(v).trip(trip)
                .expenseType(ExpenseType.DRIVER_ALLOWANCE).amount(new BigDecimal("1200.00")).expenseDate(LocalDate.now()).build();
        Expense other = Expense.builder().expenseId(3L).vehicle(v).trip(trip)
                .expenseType(ExpenseType.PARKING).amount(new BigDecimal("400.00")).expenseDate(LocalDate.now()).build();

        when(tripRepository.findById(100L)).thenReturn(Optional.of(trip));
        when(fuelLogRepository.findByTripTripId(100L)).thenReturn(List.of(fl));
        when(expenseRepository.findByTripTripId(100L)).thenReturn(List.of(toll, driverExp, other));

        TripProfitabilityDto dto = profitabilityService.calculateTripProfitability(100L);

        assertFalse(dto.usingEstimatedCost());
        assertEquals(new BigDecimal("7000.00"), dto.actualRecordedCost());
        assertEquals(new BigDecimal("18000.00"), dto.profitOrLoss());
        assertEquals(72.0, dto.profitMarginPercent());
        assertEquals(new BigDecimal("14.00"), dto.costPerKm());
        assertEquals(new BigDecimal("50.00"), dto.revenuePerKm());
    }

    @Test
    void simulatorComparesScenariosAndNeverPersistsTrips() {
        Vehicle vA = Vehicle.builder()
                .vehicleId(1L).registrationNumber("VEH-A").vehicleName("Tata Ace")
                .vehicleModel("2024").vehicleType("LCV").maximumLoadCapacity(1500.0)
                .currentOdometer(10000.0).acquisitionCost(new BigDecimal("700000"))
                .status(VehicleStatus.AVAILABLE).fuelType("DIESEL").expectedFuelEfficiencyKmPerL(15.0).build();
        Vehicle vB = Vehicle.builder()
                .vehicleId(2L).registrationNumber("VEH-B").vehicleName("BharatBenz")
                .vehicleModel("2023").vehicleType("HGV").maximumLoadCapacity(10000.0)
                .currentOdometer(50000.0).acquisitionCost(new BigDecimal("2800000"))
                .status(VehicleStatus.AVAILABLE).fuelType("DIESEL").expectedFuelEfficiencyKmPerL(5.5).build();

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vA));
        when(vehicleRepository.findById(2L)).thenReturn(Optional.of(vB));
        when(fuelLogRepository.findByVehicle(any())).thenReturn(List.of());

        SimulationRequest req = new SimulationRequest(List.of(
                new ScenarioInput("Scenario A", 1L, 300.0, 1200.0, 100.0, new BigDecimal("20000"), "Route 1"),
                new ScenarioInput("Scenario B", 2L, 300.0, 1200.0, 100.0, new BigDecimal("20000"), "Route 1"),
                new ScenarioInput("Scenario C", 1L, 320.0, 1200.0, 110.0, new BigDecimal("20000"), "Route 2")
        ));

        SimulationComparisonResponse res = simulatorService.simulate(req);

        assertFalse(res.saved());
        assertEquals(3, res.results().size());
        assertEquals("Scenario A", res.bestProfitScenario());
        assertEquals("Scenario A", res.lowestCostScenario());
        assertTrue(res.results().get(0).isEstimate());
        assertTrue(res.results().get(1).profitDeltaVsBaseline().compareTo(BigDecimal.ZERO) < 0);
        verifyNoInteractions(tripRepository);
    }
}

