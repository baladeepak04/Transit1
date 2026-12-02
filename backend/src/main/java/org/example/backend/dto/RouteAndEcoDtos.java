package org.example.backend.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class RouteAndEcoDtos {
    private RouteAndEcoDtos() {}

    public record RouteEstimateRequest(
            @NotBlank(message = "Source is required")
            String source,
            @NotBlank(message = "Destination is required")
            String destination,
            Double sourceLat,
            Double sourceLng,
            Double destLat,
            Double destLng
    ) {}

    public record LatLng(double lat, double lng) {}

    public record RouteAlternative(
            int index,
            String label,
            double distanceKm,
            double durationMinutes,
            List<LatLng> pathCoordinates
    ) {}

    public record RouteEstimateResponse(
            String source,
            String destination,
            double sourceLat,
            double sourceLng,
            double destLat,
            double destLng,
            double distanceKm,
            double durationMinutes,
            List<LatLng> pathCoordinates,
            List<RouteAlternative> alternatives,
            String routingSource,
            boolean isEstimatedFallback,
            String notice
    ) {}

    public record VehicleEcoMetricDto(
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            String vehicleType,
            String fuelType,
            double effectiveKmPerLiter,
            String efficiencySource,
            double emissionFactorKgPerL,
            double totalFuelLiters,
            double totalDistanceKm,
            double estimatedCo2Kg,
            double co2GramsPerKm,
            BigDecimal estimatedFuelCostPerKm
    ) {}

    public record EcoComparisonHighlight(
            String efficientVehicle,
            String comparisonVehicle,
            double referenceDistanceKm,
            double fuelSavedLiters,
            BigDecimal costSaved,
            double co2SavedKg,
            String summary
    ) {}

    public record EcoFleetAnalyticsResponse(
            boolean isEstimate,
            String methodologyNote,
            Map<String, Double> emissionFactorsKgPerLiter,
            double totalFuelLiters,
            double totalDistanceKm,
            double totalEstimatedCo2Kg,
            double avgCo2GramsPerKm,
            double avgCo2KgPerTrip,
            double avgFleetKmPerLiter,
            EcoComparisonHighlight savingsOpportunity,
            List<VehicleEcoMetricDto> vehicleMetrics
    ) {}
}

