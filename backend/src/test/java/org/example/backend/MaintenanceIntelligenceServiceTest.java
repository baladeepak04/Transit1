package org.example.backend;

import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.IntelligenceDtos.MaintenanceIntelligenceResponse;
import org.example.backend.entity.FuelLog;
import org.example.backend.entity.MaintenanceLog;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.MaintenanceStatus;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.FuelLogRepository;
import org.example.backend.repository.MaintenanceLogRepository;
import org.example.backend.repository.VehicleRepository;
import org.example.backend.service.FleetMetricsHelper;
import org.example.backend.service.MaintenanceIntelligenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaintenanceIntelligenceServiceTest {

    @Mock private VehicleRepository vehicleRepository;
    @Mock private MaintenanceLogRepository maintenanceLogRepository;
    @Mock private FuelLogRepository fuelLogRepository;

    private MaintenanceIntelligenceService service;

    @BeforeEach
    void setUp() {
        OperationalConfigProperties config = new OperationalConfigProperties();
        FleetMetricsHelper helper = new FleetMetricsHelper(config);
        service = new MaintenanceIntelligenceService(
                vehicleRepository, maintenanceLogRepository, fuelLogRepository, helper, config
        );
    }

    @Test
    void detectsOverdueServiceAndDecliningFuelEfficiency() {
        Vehicle v = Vehicle.builder()
                .vehicleId(1L).registrationNumber("TN 01 TEST").vehicleName("Truck")
                .vehicleModel("2022").vehicleType("HGV").maximumLoadCapacity(10000.0)
                .currentOdometer(92000.0).lastServiceOdometer(75000.0).serviceIntervalKm(15000.0)
                .lastServiceDate(LocalDate.now().minusDays(200))
                .acquisitionCost(new BigDecimal("2500000")).status(VehicleStatus.AVAILABLE).build();

        FuelLog early = FuelLog.builder().vehicle(v).liters(50.0).fuelConsumed(500.0) // 10 km/L
                .odometerReading(91000.0).fuelDate(LocalDate.now().minusDays(20)).cost(new BigDecimal("5000")).build();
        FuelLog recent = FuelLog.builder().vehicle(v).liters(80.0).fuelConsumed(500.0) // 6.25 km/L (-37.5%)
                .odometerReading(91500.0).fuelDate(LocalDate.now().minusDays(5)).cost(new BigDecimal("8000")).build();

        when(vehicleRepository.findAll()).thenReturn(List.of(v));
        when(maintenanceLogRepository.findByVehicleVehicleIdOrderByStartDateDesc(1L)).thenReturn(List.of(
                MaintenanceLog.builder().maintenanceId(1L).vehicle(v).status(MaintenanceStatus.COMPLETED)
                        .cost(new BigDecimal("5000")).startDate(LocalDate.now().minusDays(30)).build()
        ));
        when(fuelLogRepository.findByVehicleOrderByFuelDateAscOdometerReadingAsc(v)).thenReturn(List.of(early, recent));

        MaintenanceIntelligenceResponse res = service.analyzeFleetMaintenance();

        assertEquals(1, res.criticalCount());
        assertTrue(res.alerts().stream().anyMatch(a -> "MAINTENANCE_OVERDUE".equals(a.alertType())));
        assertTrue(res.alerts().stream().anyMatch(a -> "FUEL_EFFICIENCY_DECLINING".equals(a.alertType())));
        assertTrue(res.alerts().stream().anyMatch(a -> "INSPECTION_OVERDUE_TIME".equals(a.alertType())));
    }
}

