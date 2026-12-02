package org.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backend.dto.RouteAndEcoDtos.LatLng;
import org.example.backend.dto.RouteAndEcoDtos.RouteEstimateRequest;
import org.example.backend.dto.RouteAndEcoDtos.RouteEstimateResponse;
import org.example.backend.entity.Trip;
import org.example.backend.enums.TripStatus;
import org.example.backend.repository.TripRepository;
import org.example.backend.service.RouteIntelligenceService;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RouteIntelligenceService routeIntelligenceService;
    private final TripRepository tripRepository;

    public record FleetCorridorDto(
            Long tripId,
            String source,
            String destination,
            String status,
            String registrationNumber,
            String vehicleName,
            String driverName,
            double distanceKm,
            double sourceLat,
            double sourceLng,
            double destLat,
            double destLng
    ) {}

    @PostMapping("/estimate")
    public RouteEstimateResponse estimate(@Valid @RequestBody RouteEstimateRequest request) {
        return routeIntelligenceService.estimateRoute(request);
    }

    @GetMapping("/corridors")
    public List<FleetCorridorDto> getFleetCorridors() {
        List<Trip> trips = tripRepository.findAll().stream()
                .filter(t -> t.getStatus() != TripStatus.CANCELLED)
                .sorted(Comparator.comparing(Trip::getTripId).reversed())
                .toList();

        List<FleetCorridorDto> result = new ArrayList<>();
        for (Trip t : trips) {
            LatLng src = (t.getSourceLat() != null && t.getSourceLng() != null)
                    ? new LatLng(t.getSourceLat(), t.getSourceLng())
                    : routeIntelligenceService.resolveKnownCityOrNull(t.getSource());
            LatLng dst = (t.getDestLat() != null && t.getDestLng() != null)
                    ? new LatLng(t.getDestLat(), t.getDestLng())
                    : routeIntelligenceService.resolveKnownCityOrNull(t.getDestination());
            if (src == null || dst == null) continue;

            double dist = t.getActualDistance() != null && t.getActualDistance() > 0
                    ? t.getActualDistance()
                    : (t.getPlannedDistance() != null ? t.getPlannedDistance() : 0.0);

            result.add(new FleetCorridorDto(
                    t.getTripId(),
                    t.getSource(),
                    t.getDestination(),
                    t.getStatus().name(),
                    t.getVehicle() != null ? t.getVehicle().getRegistrationNumber() : "—",
                    t.getVehicle() != null ? t.getVehicle().getVehicleName() : "—",
                    t.getDriver() != null ? t.getDriver().getName() : "—",
                    dist,
                    src.lat(),
                    src.lng(),
                    dst.lat(),
                    dst.lng()
            ));
        }
        return result;
    }
}
