package org.example.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

public final class SimulatorDtos {
    private SimulatorDtos() {}

    public record ScenarioInput(
            @NotBlank(message = "Scenario name is required")
            String scenarioName,

            @NotNull(message = "Vehicle ID is required")
            Long vehicleId,

            @NotNull(message = "Planned distance is required")
            @Positive(message = "Distance must be greater than zero")
            Double plannedDistanceKm,

            @NotNull(message = "Cargo weight is required")
            @Positive(message = "Cargo weight must be greater than zero")
            Double cargoWeightKg,

            @NotNull(message = "Fuel price is required")
            @Positive(message = "Fuel price must be greater than zero")
            Double fuelPricePerLiter,

            @NotNull(message = "Expected revenue is required")
            @DecimalMin(value = "0.0", inclusive = true, message = "Expected revenue cannot be negative")
            BigDecimal expectedRevenue,

            String routeLabel
    ) {}

    public record SimulationRequest(
            @NotEmpty(message = "At least one scenario is required")
            @Valid
            List<ScenarioInput> scenarios
    ) {}

    public record ScenarioResult(
            String scenarioName,
            String routeLabel,
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            String vehicleType,
            String fuelType,
            double plannedDistanceKm,
            double cargoWeightKg,
            double fuelPricePerLiter,
            double utilizationPercent,
            double effectiveKmPerLiter,
            String efficiencySource,
            double estimatedFuelLiters,
            BigDecimal estimatedFuelCost,
            BigDecimal estimatedTollCost,
            BigDecimal estimatedDriverAllowance,
            BigDecimal estimatedOtherCost,
            BigDecimal estimatedTotalCost,
            BigDecimal expectedRevenue,
            BigDecimal expectedProfit,
            double profitMarginPercent,
            BigDecimal costPerKm,
            double estimatedCo2Kg,
            BigDecimal costDeltaVsBaseline,
            BigDecimal profitDeltaVsBaseline,
            double co2DeltaVsBaseline,
            boolean capacitySufficient,
            List<String> warnings,
            boolean isEstimate
    ) {}

    public record SimulationComparisonResponse(
            boolean saved,
            String notice,
            String bestProfitScenario,
            String lowestCostScenario,
            String lowestEmissionsScenario,
            List<ScenarioResult> results
    ) {}
}

