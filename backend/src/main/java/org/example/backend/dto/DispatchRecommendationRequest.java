package org.example.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.example.backend.enums.OptimizationObjective;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DispatchRecommendationRequest(
        @NotBlank(message = "Source is required")
        String source,

        @NotBlank(message = "Destination is required")
        String destination,

        @NotNull(message = "Cargo weight is required")
        @Positive(message = "Cargo weight must be greater than zero")
        Double cargoWeight,

        @NotNull(message = "Planned distance is required")
        @Positive(message = "Planned distance must be greater than zero")
        Double plannedDistance,

        @DecimalMin(value = "0.0", inclusive = true, message = "Expected revenue cannot be negative")
        BigDecimal expectedRevenue,

        LocalDateTime plannedDepartureDate,

        OptimizationObjective objective,

        @Positive(message = "Fuel price must be positive")
        Double fuelPricePerLiter,

        ScoringWeights customWeights
) {
    public record ScoringWeights(
            Double cost,
            Double profit,
            Double fuelEfficiency,
            Double utilization,
            Double maintenanceRisk,
            Double driverEligibility
    ) {}
}

