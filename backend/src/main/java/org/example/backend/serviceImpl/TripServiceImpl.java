package org.example.backend.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.TripCompletionRequest;
import org.example.backend.entity.*;
import org.example.backend.enums.*;
import org.example.backend.repository.*;
import org.example.backend.service.AuditLogService;
import org.example.backend.service.FleetMetricsHelper;
import org.example.backend.service.TripService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class TripServiceImpl implements TripService {

    private final TripRepository tripRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final FuelLogRepository fuelLogRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final ExpenseRepository expenseRepository;
    private final FleetMetricsHelper metricsHelper;
    private final OperationalConfigProperties config;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    private void audit(String action, Trip trip, String summary) {
        if (auditLogService != null) {
            auditLogService.record(action, "TRIP", trip.getTripId(), summary);
        }
    }

    @Override
    public Trip saveTrip(Trip trip) {
        Vehicle vehicle = resolveVehicle(trip);
        Driver driver = resolveDriver(trip);

        trip.setVehicle(vehicle);
        trip.setDriver(driver);

        if (trip.getPlannedDepartureDate() == null) {
            trip.setPlannedDepartureDate(LocalDateTime.now());
        }
        if (trip.getStatus() == null) {
            trip.setStatus(TripStatus.DRAFT);
        }

        validateVehicleAndDriverEligibility(trip, vehicle, driver, trip.getStatus() == TripStatus.DISPATCHED);
        populateEstimatesIfMissing(trip, vehicle);

        if (trip.getStatus() == TripStatus.DISPATCHED) {
            if (trip.getDispatchTime() == null) {
                trip.setDispatchTime(LocalDateTime.now());
            }
            vehicle.setStatus(VehicleStatus.ON_TRIP);
            driver.setStatus(DriverStatus.ON_TRIP);
            vehicleRepository.save(vehicle);
            driverRepository.save(driver);
        }

        Trip saved = tripRepository.save(trip);
        audit(
                saved.getStatus() == TripStatus.DISPATCHED ? "TRIP_DISPATCHED" : "TRIP_CREATED",
                saved,
                "Trip #" + saved.getTripId() + " (" + saved.getSource() + " -> " + saved.getDestination()
                        + ") with " + vehicle.getRegistrationNumber() + " & " + driver.getName()
        );
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> getAllTrips() {
        return tripRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Trip getTripById(Long tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() -> new RuntimeException("Trip not found with id: " + tripId));
    }

    @Override
    public Trip updateTrip(Long tripId, Trip trip) {
        Trip existingTrip = getTripById(tripId);
        Vehicle vehicle = trip.getVehicle() != null && trip.getVehicle().getVehicleId() != null
                ? resolveVehicle(trip)
                : existingTrip.getVehicle();
        Driver driver = trip.getDriver() != null && trip.getDriver().getDriverId() != null
                ? resolveDriver(trip)
                : existingTrip.getDriver();

        existingTrip.setSource(trip.getSource());
        existingTrip.setDestination(trip.getDestination());
        existingTrip.setCargoWeight(trip.getCargoWeight());
        existingTrip.setPlannedDistance(trip.getPlannedDistance());
        existingTrip.setActualDistance(trip.getActualDistance());
        existingTrip.setFuelConsumed(trip.getFuelConsumed());
        existingTrip.setRevenue(trip.getRevenue());
        if (trip.getPlannedDepartureDate() != null) {
            existingTrip.setPlannedDepartureDate(trip.getPlannedDepartureDate());
        }
        if (trip.getOptimizationObjective() != null) {
            existingTrip.setOptimizationObjective(trip.getOptimizationObjective());
        }
        if (trip.getRecommendationScore() != null) {
            existingTrip.setRecommendationScore(trip.getRecommendationScore());
        }
        existingTrip.setNotes(trip.getNotes());
        existingTrip.setVehicle(vehicle);
        existingTrip.setDriver(driver);

        validateVehicleAndDriverEligibility(existingTrip, vehicle, driver, false);
        populateEstimatesIfMissing(existingTrip, vehicle);

        return tripRepository.save(existingTrip);
    }

    @Override
    public Trip dispatchTrip(Long tripId) {
        Trip trip = getTripById(tripId);
        if (trip.getStatus() != TripStatus.DRAFT) {
            throw new RuntimeException("Only DRAFT trips can be dispatched. Current status: " + trip.getStatus());
        }
        Vehicle vehicle = vehicleRepository.findById(trip.getVehicle().getVehicleId())
                .orElseThrow(() -> new RuntimeException("Vehicle not found"));
        Driver driver = driverRepository.findById(trip.getDriver().getDriverId())
                .orElseThrow(() -> new RuntimeException("Driver not found"));

        validateVehicleAndDriverEligibility(trip, vehicle, driver, true);
        populateEstimatesIfMissing(trip, vehicle);

        trip.setStatus(TripStatus.DISPATCHED);
        trip.setDispatchTime(LocalDateTime.now());
        vehicle.setStatus(VehicleStatus.ON_TRIP);
        driver.setStatus(DriverStatus.ON_TRIP);

        vehicleRepository.save(vehicle);
        driverRepository.save(driver);
        Trip saved = tripRepository.save(trip);
        audit(
                saved.getStatus() == TripStatus.DISPATCHED ? "TRIP_DISPATCHED" : "TRIP_CREATED",
                saved,
                "Trip #" + saved.getTripId() + " (" + saved.getSource() + " -> " + saved.getDestination()
                        + ") with " + vehicle.getRegistrationNumber() + " & " + driver.getName()
        );
        return saved;
    }

    @Override
    public Trip completeTrip(Long tripId, TripCompletionRequest request) {
        Trip trip = getTripById(tripId);
        if (trip.getStatus() != TripStatus.DISPATCHED) {
            throw new RuntimeException("Only DISPATCHED trips can be completed. Current status: " + trip.getStatus());
        }

        Vehicle vehicle = trip.getVehicle();
        Driver driver = trip.getDriver();

        double actualDistance = request != null && request.actualDistance() != null
                ? request.actualDistance()
                : trip.getPlannedDistance();

        double currentOdo = vehicle.getCurrentOdometer() != null ? vehicle.getCurrentOdometer() : 0.0;
        double finalOdometer = request != null && request.finalOdometer() != null
                ? request.finalOdometer()
                : currentOdo + actualDistance;

        if (finalOdometer < currentOdo) {
            throw new RuntimeException("Final odometer (" + finalOdometer
                    + " km) cannot be less than vehicle odometer (" + currentOdo + " km).");
        }

        Double fuelConsumed = request != null && request.fuelConsumed() != null
                ? request.fuelConsumed()
                : trip.getEstimatedFuelLiters();

        if (request != null && request.revenue() != null) {
            trip.setRevenue(request.revenue());
        }
        if (request != null && request.notes() != null && !request.notes().isBlank()) {
            trip.setNotes(request.notes());
        }

        trip.setActualDistance(actualDistance);
        trip.setFinalOdometer(finalOdometer);
        trip.setFuelConsumed(fuelConsumed);
        trip.setCompletionTime(LocalDateTime.now());
        trip.setStatus(TripStatus.COMPLETED);

        vehicle.setCurrentOdometer(finalOdometer);
        if (vehicle.getStatus() == VehicleStatus.ON_TRIP) {
            boolean hasActiveMaint = maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(
                    vehicle.getVehicleId(), MaintenanceStatus.ACTIVE);
            vehicle.setStatus(hasActiveMaint ? VehicleStatus.IN_SHOP : VehicleStatus.AVAILABLE);
        }
        if (driver.getStatus() == DriverStatus.ON_TRIP) {
            driver.setStatus(DriverStatus.AVAILABLE);
        }

        vehicleRepository.save(vehicle);
        driverRepository.save(driver);
        Trip savedTrip = tripRepository.save(trip);

        recordTripCompletionFinancials(savedTrip, vehicle, request, fuelConsumed, actualDistance, finalOdometer);
        audit("TRIP_COMPLETED", savedTrip,
                "Completed Trip #" + savedTrip.getTripId() + " (" + savedTrip.getSource() + " -> " + savedTrip.getDestination()
                        + ") · " + actualDistance + " km logged");
        return savedTrip;
    }

    @Override
    public Trip cancelTrip(Long tripId) {
        Trip trip = getTripById(tripId);
        if (trip.getStatus() == TripStatus.COMPLETED) {
            throw new RuntimeException("Completed trips cannot be cancelled.");
        }
        if (trip.getStatus() == TripStatus.CANCELLED) {
            return trip;
        }

        if (trip.getStatus() == TripStatus.DISPATCHED) {
            Vehicle vehicle = trip.getVehicle();
            Driver driver = trip.getDriver();
            if (vehicle != null && vehicle.getStatus() == VehicleStatus.ON_TRIP) {
                boolean hasActiveMaint = maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(
                        vehicle.getVehicleId(), MaintenanceStatus.ACTIVE);
                vehicle.setStatus(hasActiveMaint ? VehicleStatus.IN_SHOP : VehicleStatus.AVAILABLE);
                vehicleRepository.save(vehicle);
            }
            if (driver != null && driver.getStatus() == DriverStatus.ON_TRIP) {
                driver.setStatus(DriverStatus.AVAILABLE);
                driverRepository.save(driver);
            }
        }

        trip.setStatus(TripStatus.CANCELLED);
        Trip saved = tripRepository.save(trip);
        audit("TRIP_CANCELLED", saved,
                "Cancelled Trip #" + saved.getTripId() + " (" + saved.getSource() + " -> " + saved.getDestination() + ")");
        return saved;
    }

    @Override
    public void deleteTrip(Long tripId) {
        Trip trip = getTripById(tripId);
        if (trip.getStatus() == TripStatus.DISPATCHED) {
            cancelTrip(tripId);
        }
        tripRepository.delete(trip);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> getTripsByStatus(TripStatus status) {
        return tripRepository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> getTripsByVehicle(Vehicle vehicle) {
        return tripRepository.findByVehicle(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> getTripsByDriver(Driver driver) {
        return tripRepository.findByDriver(driver);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> getTripsByVehicleAndStatus(Vehicle vehicle, TripStatus status) {
        return tripRepository.findByVehicleAndStatus(vehicle, status);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> getTripsByDriverAndStatus(Driver driver, TripStatus status) {
        return tripRepository.findByDriverAndStatus(driver, status);
    }

    @Override
    @Transactional(readOnly = true)
    public long countTripsByStatus(TripStatus status) {
        return tripRepository.countByStatus(status);
    }

    private void validateVehicleAndDriverEligibility(Trip trip, Vehicle vehicle, Driver driver,
            boolean checkAvailabilityNow) {
        if (trip.getCargoWeight() > vehicle.getMaximumLoadCapacity()) {
            throw new RuntimeException(
                    String.format("Cargo weight (%.1f kg) exceeds vehicle %s capacity (%.1f kg).",
                            trip.getCargoWeight(), vehicle.getRegistrationNumber(), vehicle.getMaximumLoadCapacity()));
        }

        if (vehicle.getStatus() == VehicleStatus.RETIRED) {
            throw new RuntimeException(
                    "Vehicle " + vehicle.getRegistrationNumber() + " is retired and cannot be assigned.");
        }
        if (vehicle.getStatus() == VehicleStatus.IN_SHOP
                || maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(vehicle.getVehicleId(),
                        MaintenanceStatus.ACTIVE)) {
            throw new RuntimeException(
                    "Vehicle " + vehicle.getRegistrationNumber() + " is currently under maintenance.");
        }

        if (driver.getStatus() == DriverStatus.SUSPENDED) {
            throw new RuntimeException("Driver " + driver.getName() + " is suspended and ineligible for dispatch.");
        }

        LocalDate tripDate = trip.getPlannedDepartureDate() != null
                ? trip.getPlannedDepartureDate().toLocalDate()
                : LocalDate.now();
        if (driver.getLicenseExpiryDate() != null && driver.getLicenseExpiryDate().isBefore(tripDate)) {
            throw new RuntimeException(
                    "Driver " + driver.getName() + " license expired on " + driver.getLicenseExpiryDate() + ".");
        }

        if (driver.getAllowedVehicleTypes() != null && !driver.getAllowedVehicleTypes().isBlank()
                && vehicle.getVehicleType() != null) {
            boolean matchesType = Arrays.stream(driver.getAllowedVehicleTypes().split(","))
                    .map(String::trim)
                    .anyMatch(t -> t.equalsIgnoreCase(vehicle.getVehicleType()));
            if (!matchesType) {
                throw new RuntimeException("Driver " + driver.getName() + " is not certified for vehicle type "
                        + vehicle.getVehicleType() + ".");
            }
        }

        if (driver.getMaxDailyDistanceKm() != null && trip.getPlannedDistance() > driver.getMaxDailyDistanceKm()) {
            throw new RuntimeException(
                    String.format("Trip distance (%.1f km) exceeds driver %s limit (%.1f km).",
                            trip.getPlannedDistance(), driver.getName(), driver.getMaxDailyDistanceKm()));
        }

        if (checkAvailabilityNow) {
            if (vehicle.getStatus() != VehicleStatus.AVAILABLE
                    || tripRepository.existsByVehicleVehicleIdAndStatus(vehicle.getVehicleId(),
                            TripStatus.DISPATCHED)) {
                throw new RuntimeException(
                        "Vehicle " + vehicle.getRegistrationNumber() + " is already assigned or unavailable.");
            }
            if (driver.getStatus() != DriverStatus.AVAILABLE
                    || tripRepository.existsByDriverDriverIdAndStatus(driver.getDriverId(), TripStatus.DISPATCHED)) {
                throw new RuntimeException("Driver " + driver.getName() + " is already assigned or unavailable.");
            }
        }
    }

    private void populateEstimatesIfMissing(Trip trip, Vehicle vehicle) {
        if (trip.getEstimatedTotalCost() != null && trip.getEstimatedFuelCost() != null) {
            return;
        }
        List<FuelLog> logs = fuelLogRepository.findByVehicle(vehicle);
        FleetMetricsHelper.TripCostEstimate est = metricsHelper.estimateTripCosts(
                vehicle,
                trip.getPlannedDistance(),
                trip.getCargoWeight(),
                config.getDefaultFuelPricePerLiter(),
                logs);
        trip.setEstimatedFuelLiters(est.estimatedFuelLiters());
        trip.setEstimatedFuelCost(est.estimatedFuelCost());
        trip.setEstimatedTollCost(est.estimatedTollCost());
        trip.setEstimatedDriverAllowance(est.estimatedDriverAllowance());
        trip.setEstimatedOtherCost(est.estimatedOtherCost());
        trip.setEstimatedTotalCost(est.estimatedTotalCost());
        trip.setEstimatedCo2Kg(est.estimatedCo2Kg());
    }

    private void recordTripCompletionFinancials(
            Trip trip,
            Vehicle vehicle,
            TripCompletionRequest request,
            Double fuelConsumed,
            double actualDistance,
            double finalOdometer) {
        if (request == null) {
            return;
        }
        LocalDate today = LocalDate.now();

        if (request.fuelCost() != null && request.fuelCost().compareTo(BigDecimal.ZERO) > 0
                && fuelLogRepository.findByTripTripId(trip.getTripId()).isEmpty()) {
            double liters = fuelConsumed != null && fuelConsumed > 0 ? fuelConsumed : 1.0;
            FuelLog fuelLog = FuelLog.builder()
                    .vehicle(vehicle)
                    .trip(trip)
                    .fuelDate(today)
                    .liters(liters)
                    .cost(request.fuelCost())
                    .odometerReading(finalOdometer)
                    .fuelConsumed(actualDistance)
                    .remarks("Trip #" + trip.getTripId() + " (" + trip.getSource() + " -> " + trip.getDestination()
                            + ")")
                    .build();
            fuelLogRepository.save(fuelLog);
        }

        List<Expense> existingTripExpenses = expenseRepository.findByTripTripId(trip.getTripId());
        if (existingTripExpenses.isEmpty()) {
            saveOptionalExpense(vehicle, trip, ExpenseType.TOLL, request.tollCost(), today, "Trip toll");
            saveOptionalExpense(vehicle, trip, ExpenseType.DRIVER_ALLOWANCE, request.driverAllowance(), today,
                    "Driver trip allowance");
            saveOptionalExpense(vehicle, trip, ExpenseType.OTHER, request.otherCost(), today,
                    "Other trip operating expense");
        }
    }

    private void saveOptionalExpense(Vehicle vehicle, Trip trip, ExpenseType type, BigDecimal amount, LocalDate date,
            String desc) {
        if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) {
            expenseRepository.save(Expense.builder()
                    .vehicle(vehicle)
                    .trip(trip)
                    .expenseType(type)
                    .amount(amount)
                    .expenseDate(date)
                    .description(desc + " — #" + trip.getTripId())
                    .build());
        }
    }

    private Vehicle resolveVehicle(Trip trip) {
        if (trip.getVehicle() == null || trip.getVehicle().getVehicleId() == null) {
            throw new RuntimeException("Vehicle is required for trip.");
        }
        return vehicleRepository.findById(trip.getVehicle().getVehicleId())
                .orElseThrow(
                        () -> new RuntimeException("Vehicle not found with id: " + trip.getVehicle().getVehicleId()));
    }

    private Driver resolveDriver(Trip trip) {
        if (trip.getDriver() == null || trip.getDriver().getDriverId() == null) {
            throw new RuntimeException("Driver is required for trip.");
        }
        return driverRepository.findById(trip.getDriver().getDriverId())
                .orElseThrow(() -> new RuntimeException("Driver not found with id: " + trip.getDriver().getDriverId()));
    }
}
