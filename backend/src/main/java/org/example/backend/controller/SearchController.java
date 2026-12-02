package org.example.backend.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.Driver;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.repository.DriverRepository;
import org.example.backend.repository.TripRepository;
import org.example.backend.repository.VehicleRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;

    public record SearchHit(String type, Long id, String title, String subtitle, String status, String path) {}

    public record GlobalSearchResponse(String query, List<SearchHit> results) {}

    @GetMapping
    public GlobalSearchResponse search(@RequestParam(defaultValue = "") String q) {
        String term = q.trim().toLowerCase();
        if (term.isEmpty()) {
            return new GlobalSearchResponse(q, List.of());
        }

        List<SearchHit> hits = new java.util.ArrayList<>();

        for (Vehicle v : vehicleRepository.findAll()) {
            if (matches(term, v.getRegistrationNumber(), v.getVehicleName(), v.getVehicleModel(), v.getRegion())) {
                hits.add(new SearchHit(
                        "VEHICLE",
                        v.getVehicleId(),
                        v.getRegistrationNumber() + " — " + v.getVehicleName(),
                        v.getVehicleType() + " · " + (v.getRegion() != null ? v.getRegion() : "Unassigned"),
                        v.getStatus().name(),
                        "/vehicles"
                ));
            }
        }

        for (Driver d : driverRepository.findAll()) {
            if (matches(term, d.getName(), d.getLicenseNumber(), d.getLicenseCategory())) {
                hits.add(new SearchHit(
                        "DRIVER",
                        d.getDriverId(),
                        d.getName(),
                        d.getLicenseCategory() + " · " + d.getLicenseNumber(),
                        d.getStatus().name(),
                        "/drivers"
                ));
            }
        }

        for (Trip t : tripRepository.findAll()) {
            if (matches(term, String.valueOf(t.getTripId()), t.getSource(), t.getDestination(),
                    t.getVehicle() != null ? t.getVehicle().getRegistrationNumber() : null)) {
                hits.add(new SearchHit(
                        "TRIP",
                        t.getTripId(),
                        "Trip #" + t.getTripId() + ": " + t.getSource() + " → " + t.getDestination(),
                        (t.getVehicle() != null ? t.getVehicle().getRegistrationNumber() : "—") + " · " + t.getPlannedDistance() + " km",
                        t.getStatus().name(),
                        "/trips"
                ));
            }
        }

        return new GlobalSearchResponse(q, hits.stream().limit(15).toList());
    }

    private boolean matches(String term, String... fields) {
        for (String f : fields) {
            if (f != null && f.toLowerCase().contains(term)) {
                return true;
            }
        }
        return false;
    }
}

