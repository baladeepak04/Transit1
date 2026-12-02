package org.example.backend.dto;

import org.example.backend.enums.OptimizationObjective;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record DispatchRecommendationResponse(
        OptimizationObjective objective,
        String scoringFormula,
        Map<String, Double> appliedWeights,
        int totalVehiclesEvaluated,
        int totalDriversEvaluated,
        int eligibleCombinationsCount,
        RecommendationCandidate bestRecommendation,
        List<RecommendationCandidate> recommendations,
        List<RejectedEntity> rejectedVehicles,
        List<RejectedEntity> rejectedDrivers,
        List<String> operationalWarnings,
        SmartInsights smartInsights
) {
    public record SmartInsights(
            String marginHealth,
            BigDecimal suggestedTargetRevenue,
            BigDecimal costSavingsVsHighestEligible,
            double co2SavingsVsHighestEligibleKg,
            List<String> highlights
    ) {}
    public record RecommendationCandidate(
            int rank,
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            String vehicleType,
            String fuelType,
            Double maximumLoadCapacity,
            Double utilizationPercent,
            Long driverId,
            String driverName,
            String licenseCategory,
            Integer driverSafetyScore,
            double recommendationScore,
            ScoreBreakdown scoreBreakdown,
            double effectiveKmPerLiter,
            String efficiencySource,
            double estimatedFuelLiters,
            BigDecimal estimatedFuelCost,
            BigDecimal estimatedTripExpenses,
            BigDecimal estimatedTollCost,
            BigDecimal estimatedDriverAllowance,
            BigDecimal estimatedOtherCost,
            BigDecimal estimatedTotalCost,
            BigDecimal expectedRevenue,
            BigDecimal expectedProfit,
            double profitMarginPercent,
            double estimatedCo2Kg,
            double vehicleRiskScore,
            List<String> explanations,
            List<String> warnings
    ) {}

    public record ScoreBreakdown(
            double costScore,
            double profitScore,
            double fuelScore,
            double utilizationScore,
            double maintenanceSafetyScore,
            double driverScore
    ) {}

    public record RejectedEntity(
            Long id,
            String name,
            String secondaryInfo,
            String status,
            List<String> reasons
    ) {}
}

