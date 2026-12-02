package org.example.backend;

import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.TripCompletionRequest;
import org.example.backend.entity.Driver;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.DriverStatus;
import org.example.backend.enums.MaintenanceStatus;
import org.example.backend.enums.TripStatus;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.*;
import org.example.backend.service.FleetMetricsHelper;
import org.example.backend.serviceImpl.TripServiceImpl;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripServiceLifecycleTest {

    @Mock private TripRepository tripRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private FuelLogRepository fuelLogRepository;
    @Mock private MaintenanceLogRepository maintenanceLogRepository;
    @Mock private ExpenseRepository expenseRepository;

    private TripServiceImpl tripService;

    @BeforeEach
    void setUp() {
        OperationalConfigProperties config = new OperationalConfigProperties();
        FleetMetricsHelper helper = new FleetMetricsHelper(config);
        tripService = new TripServiceImpl(
                tripRepository, vehicleRepository, driverRepository,
                fuelLogRepository, maintenanceLogRepository, expenseRepository, helper, config
        );
    }

    @Test
    void rejectsTripWhenCargoExceedsCapacity() {
        Vehicle v = Vehicle.builder().vehicleId(1L).registrationNumber("TN 01 A").vehicleType("LCV")
                .maximumLoadCapacity(1500.0).currentOdometer(1000.0).status(VehicleStatus.AVAILABLE).build();
        Driver d = Driver.builder().driverId(1L).name("Raj").licenseExpiryDate(LocalDate.now().plusYears(1))
                .status(DriverStatus.AVAILABLE).build();

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(v));
        when(driverRepository.findById(1L)).thenReturn(Optional.of(d));

        Trip trip = Trip.builder().source("A").destination("B").cargoWeight(2000.0)
                .plannedDistance(100.0).vehicle(v).driver(d).build();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> tripService.saveTrip(trip));
        assertTrue(ex.getMessage().contains("exceeds vehicle"));
    }

    @Test
    void rejectsDispatchWhenDriverLicenseExpired() {
        Vehicle v = Vehicle.builder().vehicleId(1L).registrationNumber("TN 01 A").vehicleType("LCV")
                .maximumLoadCapacity(2500.0).currentOdometer(1000.0).status(VehicleStatus.AVAILABLE).build();
        Driver d = Driver.builder().driverId(1L).name("Expired").licenseExpiryDate(LocalDate.now().minusDays(1))
                .status(DriverStatus.AVAILABLE).build();

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(v));
        when(driverRepository.findById(1L)).thenReturn(Optional.of(d));
        when(maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(1L, MaintenanceStatus.ACTIVE)).thenReturn(false);

        Trip trip = Trip.builder().source("A").destination("B").cargoWeight(1000.0)
                .plannedDistance(100.0).status(TripStatus.DISPATCHED).vehicle(v).driver(d).build();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> tripService.saveTrip(trip));
        assertTrue(ex.getMessage().contains("license expired"));
    }

    @Test
    void completesDispatchedTripAndReleasesVehicleAndDriver() {
        Vehicle v = Vehicle.builder().vehicleId(1L).registrationNumber("TN 01 A").vehicleType("LCV")
                .maximumLoadCapacity(2500.0).currentOdometer(1000.0).status(VehicleStatus.ON_TRIP).build();
        Driver d = Driver.builder().driverId(1L).name("Raj").licenseExpiryDate(LocalDate.now().plusYears(1))
                .status(DriverStatus.ON_TRIP).build();
        Trip trip = Trip.builder().tripId(5L).source("A").destination("B").cargoWeight(1000.0)
                .plannedDistance(200.0).status(TripStatus.DISPATCHED).vehicle(v).driver(d).build();

        when(tripRepository.findById(5L)).thenReturn(Optional.of(trip));
        when(tripRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(driverRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(1L, MaintenanceStatus.ACTIVE)).thenReturn(false);
        when(fuelLogRepository.findByTripTripId(5L)).thenReturn(List.of());
        when(expenseRepository.findByTripTripId(5L)).thenReturn(List.of());

        Trip completed = tripService.completeTrip(5L, new TripCompletionRequest(
                210.0, 1210.0, 20.0, new BigDecimal("18000"), new BigDecimal("2000"),
                new BigDecimal("400"), new BigDecimal("500"), new BigDecimal("100"), "Done"
        ));

        assertEquals(TripStatus.COMPLETED, completed.getStatus());
        assertEquals(VehicleStatus.AVAILABLE, v.getStatus());
        assertEquals(DriverStatus.AVAILABLE, d.getStatus());
        assertEquals(1210.0, v.getCurrentOdometer());
    }
}

