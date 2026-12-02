package org.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backend.dto.TripCompletionRequest;
import org.example.backend.entity.Driver;
import org.example.backend.entity.Trip;
import org.example.backend.entity.User;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.TripStatus;
import org.example.backend.repository.DriverRepository;
import org.example.backend.service.DriverService;
import org.example.backend.service.TripService;
import org.example.backend.service.VehicleService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;
    private final VehicleService vehicleService;
    private final DriverService driverService;
    private final DriverRepository driverRepository;

    @GetMapping
    public List<Trip> getAll(
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false) Long vehicleId,
            @RequestParam(required = false) Long driverId,
            Authentication auth
    ) {
        if (isDriverRole(auth)) {
            Optional<Driver> linked = resolveLinkedDriver(auth);
            if (linked.isPresent()) {
                return status != null
                        ? tripService.getTripsByDriverAndStatus(linked.get(), status)
                        : tripService.getTripsByDriver(linked.get());
            }
        }
        if (vehicleId != null) {
            Vehicle vehicle = vehicleService.getVehicleById(vehicleId);
            return status != null
                    ? tripService.getTripsByVehicleAndStatus(vehicle, status)
                    : tripService.getTripsByVehicle(vehicle);
        }
        if (driverId != null) {
            Driver driver = driverService.getDriverById(driverId);
            return status != null
                    ? tripService.getTripsByDriverAndStatus(driver, status)
                    : tripService.getTripsByDriver(driver);
        }
        if (status != null) return tripService.getTripsByStatus(status);
        return tripService.getAllTrips();
    }

    @GetMapping("/{id}")
    public Trip getById(@PathVariable Long id) {
        return tripService.getTripById(id);
    }

    @GetMapping("/stats/count-by-status")
    public Object countByStatus() {
        return java.util.Arrays.stream(TripStatus.values())
                .collect(java.util.stream.Collectors.toMap(s -> s, tripService::countTripsByStatus));
    }

    @PostMapping
    public Trip create(@Valid @RequestBody Trip trip) {
        return tripService.saveTrip(trip);
    }

    @PutMapping("/{id}")
    public Trip update(@PathVariable Long id, @Valid @RequestBody Trip trip) {
        return tripService.updateTrip(id, trip);
    }

    @PostMapping("/{id}/dispatch")
    public Trip dispatch(@PathVariable Long id) {
        return tripService.dispatchTrip(id);
    }

    @PostMapping("/{id}/complete")
    public Trip complete(@PathVariable Long id, @Valid @RequestBody(required = false) TripCompletionRequest request, Authentication auth) {
        if (isDriverRole(auth)) {
            Optional<Driver> linked = resolveLinkedDriver(auth);
            if (linked.isPresent()) {
                Trip existing = tripService.getTripById(id);
                if (existing.getDriver() == null || !existing.getDriver().getDriverId().equals(linked.get().getDriverId())) {
                    throw new AccessDeniedException("Drivers can only complete trips assigned to their profile.");
                }
            }
        }
        return tripService.completeTrip(id, request);
    }

    private boolean isDriverRole(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_DRIVER".equals(a.getAuthority()));
    }

    private Optional<Driver> resolveLinkedDriver(Authentication auth) {
        if (auth == null) return Optional.empty();
        String email = (auth.getPrincipal() instanceof User u) ? u.getEmail() : auth.getName();
        if (email == null || email.isBlank()) return Optional.empty();
        return driverRepository.findByAccountEmailIgnoreCase(email);
    }

    @PostMapping("/{id}/cancel")
    public Trip cancel(@PathVariable Long id) {
        return tripService.cancelTrip(id);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        tripService.deleteTrip(id);
    }
}
