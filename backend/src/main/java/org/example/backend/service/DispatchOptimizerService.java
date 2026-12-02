package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.DispatchRecommendationRequest;
import org.example.backend.dto.DispatchRecommendationResponse;
import org.example.backend.dto.DispatchRecommendationResponse.RecommendationCandidate;
import org.example.backend.dto.DispatchRecommendationResponse.RejectedEntity;
import org.example.backend.dto.DispatchRecommendationResponse.ScoreBreakdown;
import org.example.backend.entity.*;
import org.example.backend.enums.*;
import org.example.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DispatchOptimizerService {

    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;
    private final FuelLogRepository fuelLogRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final FleetMetricsHelper metricsHelper;
    private final OperationalConfigProperties config;

    public DispatchRecommendationResponse recommend(DispatchRecommendationRequest request) {
        OptimizationObjective objective = request.objective() != null
                ? request.objective()
                : OptimizationObjective.BALANCED;
        double fuelPrice = request.fuelPricePerLiter() != null
                ? request.fuelPricePerLiter()
                : config.getDefaultFuelPricePerLiter();
        BigDecimal revenue = request.expectedRevenue() != null
                ? request.expectedRevenue()
                : BigDecimal.ZERO;
        LocalDate tripDate = request.plannedDepartureDate() != null
                ? request.plannedDepartureDate().toLocalDate()
                : LocalDate.now();

        Map<String, Double> weights = resolveWeights(objective, request.customWeights());

        List<Vehicle> allVehicles = vehicleRepository.findAll();
        List<Driver> allDrivers = driverRepository.findAll();

        List<Vehicle> eligibleVehicles = new ArrayList<>();
        List<RejectedEntity> rejectedVehicles = new ArrayList<>();

        for (Vehicle v : allVehicles) {
            List<String> reasons = evaluateVehicleEligibility(v, request.cargoWeight());
            if (reasons.isEmpty()) {
                eligibleVehicles.add(v);
            } else {
                rejectedVehicles.add(new RejectedEntity(
                        v.getVehicleId(),
                        v.getRegistrationNumber(),
                        v.getVehicleName() + " (" + v.getVehicleType() + ", " + v.getMaximumLoadCapacity() + " kg)",
                        v.getStatus().name(),
                        reasons
                ));
            }
        }

        List<Driver> eligibleDrivers = new ArrayList<>();
        List<RejectedEntity> rejectedDrivers = new ArrayList<>();

        for (Driver d : allDrivers) {
            List<String> reasons = evaluateDriverEligibility(d, tripDate, request.plannedDistance());
            if (reasons.isEmpty()) {
                eligibleDrivers.add(d);
            } else {
                rejectedDrivers.add(new RejectedEntity(
                        d.getDriverId(),
                        d.getName(),
                        d.getLicenseCategory() + " · Exp: " + d.getLicenseExpiryDate(),
                        d.getStatus().name(),
                        reasons
                ));
            }
        }

        List<RawCandidate> rawCandidates = new ArrayList<>();
        Map<Long, FleetMetricsHelper.TripCostEstimate> estimatesByVehicle = new HashMap<>();
        Map<Long, Double> riskByVehicle = new HashMap<>();

        for (Vehicle v : eligibleVehicles) {
            List<FuelLog> fuelLogs = fuelLogRepository.findByVehicle(v);
            List<MaintenanceLog> maintLogs = maintenanceLogRepository.findByVehicle(v);

            FleetMetricsHelper.TripCostEstimate estimate = metricsHelper.estimateTripCosts(
                    v, request.plannedDistance(), request.cargoWeight(), fuelPrice, fuelLogs
            );
            double riskScore = metricsHelper.computeVehicleRiskScore(v, maintLogs);
            estimatesByVehicle.put(v.getVehicleId(), estimate);
            riskByVehicle.put(v.getVehicleId(), riskScore);

            for (Driver d : eligibleDrivers) {
                if (!isDriverCertifiedForVehicle(d, v)) {
                    continue;
                }
                rawCandidates.add(new RawCandidate(v, d, estimate, riskScore));
            }
        }

        List<String> globalWarnings = new ArrayList<>();
        if (eligibleVehicles.isEmpty()) {
            globalWarnings.add("No eligible vehicles available for " + request.cargoWeight() + " kg cargo.");
        }
        if (eligibleDrivers.isEmpty()) {
            globalWarnings.add("No eligible drivers available with valid license for " + tripDate + ".");
        }
        if (!eligibleVehicles.isEmpty() && !eligibleDrivers.isEmpty() && rawCandidates.isEmpty()) {
            globalWarnings.add("No available driver holds certification for the eligible vehicle types.");
        }

        List<RecommendationCandidate> ranked = scoreAndRank(
                rawCandidates, revenue, request.cargoWeight(), tripDate, weights
        );

        RecommendationCandidate best = ranked.isEmpty() ? null : ranked.get(0);
        if (best != null && best.expectedProfit().compareTo(BigDecimal.ZERO) <= 0) {
            globalWarnings.add("Best option is projected at a loss or break-even (" + best.expectedProfit() + "). Review pricing or route.");
        }

        String formulaDesc = String.format(
                "Score = %.2f*Cost + %.2f*Profit + %.2f*Fuel + %.2f*Utilization + %.2f*MaintenanceSafety + %.2f*Driver",
                weights.get("cost"), weights.get("profit"), weights.get("fuelEfficiency"),
                weights.get("utilization"), weights.get("maintenanceRisk"), weights.get("driverEligibility")
        );

        DispatchRecommendationResponse.SmartInsights insights = buildSmartInsights(best, ranked, revenue);

        return new DispatchRecommendationResponse(
                objective,
                formulaDesc,
                weights,
                allVehicles.size(),
                allDrivers.size(),
                ranked.size(),
                best,
                ranked,
                rejectedVehicles,
                rejectedDrivers,
                globalWarnings,
                insights
        );
    }

    private DispatchRecommendationResponse.SmartInsights buildSmartInsights(
            RecommendationCandidate best,
            List<RecommendationCandidate> ranked,
            BigDecimal revenue
    ) {
        if (best == null) {
            return new DispatchRecommendationResponse.SmartInsights(
                    "UNAVAILABLE",
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    0.0,
                    List.of("Add an available vehicle with sufficient capacity or an eligible driver to unlock recommendations.")
            );
        }

        double margin = best.profitMarginPercent();
        String marginHealth;
        if (best.expectedProfit().compareTo(BigDecimal.ZERO) <= 0) marginHealth = "LOSS_RISK";
        else if (margin >= 30.0) marginHealth = "STRONG";
        else if (margin >= 12.0) marginHealth = "MODERATE";
        else marginHealth = "THIN";

        BigDecimal targetRev = best.estimatedTotalCost()
                .divide(BigDecimal.valueOf(0.72), 0, RoundingMode.CEILING);

        RecommendationCandidate highestCost = ranked.stream()
                .max(Comparator.comparing(RecommendationCandidate::estimatedTotalCost))
                .orElse(best);
        RecommendationCandidate highestCo2 = ranked.stream()
                .max(Comparator.comparingDouble(RecommendationCandidate::estimatedCo2Kg))
                .orElse(best);

        BigDecimal costSavings = highestCost.estimatedTotalCost()
                .subtract(best.estimatedTotalCost())
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        double co2Savings = FleetMetricsHelper.round2(
                Math.max(0.0, highestCo2.estimatedCo2Kg() - best.estimatedCo2Kg())
        );

        List<String> highlights = new ArrayList<>();
        if (costSavings.compareTo(BigDecimal.ZERO) > 0) {
            highlights.add(String.format("Saves ₹%.0f vs highest-cost eligible option (%s).",
                    costSavings.doubleValue(), highestCost.registrationNumber()));
        }
        if (co2Savings > 0) {
            highlights.add(String.format("Reduces emissions by %.1f kg CO₂ vs %s.",
                    co2Savings, highestCo2.registrationNumber()));
        }
        if (revenue.compareTo(targetRev) < 0) {
            highlights.add(String.format("Quote ≥ ₹%.0f to achieve a 28%% target operating margin.",
                    targetRev.doubleValue()));
        } else {
            highlights.add(String.format("Healthy %.1f%% margin (exceeds 28%% target benchmark of ₹%.0f).",
                    margin, targetRev.doubleValue()));
        }

        return new DispatchRecommendationResponse.SmartInsights(
                marginHealth,
                targetRev,
                costSavings,
                co2Savings,
                highlights
        );
    }

    private List<String> evaluateVehicleEligibility(Vehicle v, double cargoWeight) {
        List<String> reasons = new ArrayList<>();
        if (v.getStatus() == VehicleStatus.RETIRED) {
            reasons.add("Vehicle is retired");
        } else if (v.getStatus() == VehicleStatus.IN_SHOP) {
            reasons.add("Vehicle under maintenance (IN_SHOP)");
        } else if (v.getStatus() == VehicleStatus.ON_TRIP
                || tripRepository.existsByVehicleVehicleIdAndStatus(v.getVehicleId(), TripStatus.DISPATCHED)) {
            reasons.add("Vehicle already assigned to an active trip");
        }
        if (maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(v.getVehicleId(), MaintenanceStatus.ACTIVE)) {
            if (!reasons.contains("Vehicle under maintenance (IN_SHOP)")) {
                reasons.add("Vehicle has active maintenance log");
            }
        }
        if (v.getMaximumLoadCapacity() == null || v.getMaximumLoadCapacity() < cargoWeight) {
            reasons.add(String.format("Insufficient vehicle capacity (%.0f kg < %.0f kg required)",
                    v.getMaximumLoadCapacity() != null ? v.getMaximumLoadCapacity() : 0.0, cargoWeight));
        }
        return reasons;
    }

    private List<String> evaluateDriverEligibility(Driver d, LocalDate tripDate, double plannedDistance) {
        List<String> reasons = new ArrayList<>();
        if (d.getStatus() == DriverStatus.SUSPENDED) {
            reasons.add("Driver is suspended");
        } else if (d.getStatus() == DriverStatus.OFF_DUTY) {
            reasons.add("Driver is off duty");
        } else if (d.getStatus() == DriverStatus.ON_TRIP
                || tripRepository.existsByDriverDriverIdAndStatus(d.getDriverId(), TripStatus.DISPATCHED)) {
            reasons.add("Driver already assigned to an active trip");
        }
        if (d.getLicenseExpiryDate() == null || d.getLicenseExpiryDate().isBefore(tripDate)) {
            reasons.add("Driver license expired (" + d.getLicenseExpiryDate() + ")");
        }
        if (d.getMaxDailyDistanceKm() != null && plannedDistance > d.getMaxDailyDistanceKm()) {
            reasons.add(String.format("Planned distance (%.0f km) exceeds driver daily limit (%.0f km)",
                    plannedDistance, d.getMaxDailyDistanceKm()));
        }
        return reasons;
    }

    private boolean isDriverCertifiedForVehicle(Driver d, Vehicle v) {
        if (d.getAllowedVehicleTypes() == null || d.getAllowedVehicleTypes().isBlank() || v.getVehicleType() == null) {
            return true;
        }
        return Arrays.stream(d.getAllowedVehicleTypes().split(","))
                .map(String::trim)
                .anyMatch(t -> t.equalsIgnoreCase(v.getVehicleType()));
    }

    private List<RecommendationCandidate> scoreAndRank(
            List<RawCandidate> candidates,
            BigDecimal revenue,
            double cargoWeight,
            LocalDate tripDate,
            Map<String, Double> weights
    ) {
        if (candidates.isEmpty()) {
            return List.of();
        }

        double minCost = candidates.stream().mapToDouble(c -> c.estimate.estimatedTotalCost().doubleValue()).min().orElse(0);
        double maxCost = candidates.stream().mapToDouble(c -> c.estimate.estimatedTotalCost().doubleValue()).max().orElse(0);

        double minEff = candidates.stream().mapToDouble(c -> c.estimate.effectiveKmPerLiter()).min().orElse(0);
        double maxEff = candidates.stream().mapToDouble(c -> c.estimate.effectiveKmPerLiter()).max().orElse(0);

        double minProfit = candidates.stream()
                .mapToDouble(c -> revenue.subtract(c.estimate.estimatedTotalCost()).doubleValue())
                .min().orElse(0);
        double maxProfit = candidates.stream()
                .mapToDouble(c -> revenue.subtract(c.estimate.estimatedTotalCost()).doubleValue())
                .max().orElse(0);

        List<ScoredItem> scored = new ArrayList<>();
        for (RawCandidate rc : candidates) {
            Vehicle v = rc.vehicle;
            Driver d = rc.driver;
            FleetMetricsHelper.TripCostEstimate est = rc.estimate;

            double costVal = est.estimatedTotalCost().doubleValue();
            BigDecimal expectedProfit = revenue.subtract(est.estimatedTotalCost()).setScale(2, RoundingMode.HALF_UP);
            double profitVal = expectedProfit.doubleValue();
            double marginPct = revenue.compareTo(BigDecimal.ZERO) > 0
                    ? FleetMetricsHelper.round2((profitVal / revenue.doubleValue()) * 100.0)
                    : 0.0;

            double utilizationPct = FleetMetricsHelper.round2(
                    FleetMetricsHelper.clamp((cargoWeight / v.getMaximumLoadCapacity()) * 100.0, 0.0, 100.0)
            );

            double costScore = normalizeLowerBetter(costVal, minCost, maxCost);
            double profitScore = computeProfitScore(profitVal, marginPct, minProfit, maxProfit, revenue);
            double fuelScore = normalizeHigherBetter(est.effectiveKmPerLiter(), minEff, maxEff);
            double utilScore = computeUtilizationScore(utilizationPct);
            double maintSafetyScore = FleetMetricsHelper.round2(100.0 - rc.riskScore);

            long daysToExpiry = ChronoUnit.DAYS.between(tripDate, d.getLicenseExpiryDate());
            double driverBase = d.getSafetyScore() != null ? d.getSafetyScore() : 75.0;
            double expiryPenalty = daysToExpiry <= config.getLicenseWarningDays() ? 10.0 : 0.0;
            double driverScore = FleetMetricsHelper.round2(FleetMetricsHelper.clamp(driverBase - expiryPenalty, 0.0, 100.0));

            double totalScore = FleetMetricsHelper.round2(
                    weights.get("cost") * costScore
                            + weights.get("profit") * profitScore
                            + weights.get("fuelEfficiency") * fuelScore
                            + weights.get("utilization") * utilScore
                            + weights.get("maintenanceRisk") * maintSafetyScore
                            + weights.get("driverEligibility") * driverScore
            );

            List<String> explanations = buildExplanations(v, d, est, utilizationPct, expectedProfit, marginPct, rc.riskScore, daysToExpiry);
            List<String> warnings = buildCandidateWarnings(v, d, expectedProfit, rc.riskScore, daysToExpiry);

            BigDecimal tripExpenses = est.estimatedTollCost()
                    .add(est.estimatedDriverAllowance())
                    .add(est.estimatedOtherCost())
                    .setScale(2, RoundingMode.HALF_UP);

            scored.add(new ScoredItem(
                    totalScore,
                    expectedProfit,
                    est.estimatedTotalCost(),
                    driverBase,
                    new RecommendationCandidate(
                            0,
                            v.getVehicleId(),
                            v.getRegistrationNumber(),
                            v.getVehicleName(),
                            v.getVehicleType(),
                            v.getFuelType(),
                            v.getMaximumLoadCapacity(),
                            utilizationPct,
                            d.getDriverId(),
                            d.getName(),
                            d.getLicenseCategory(),
                            d.getSafetyScore(),
                            totalScore,
                            new ScoreBreakdown(
                                    FleetMetricsHelper.round2(costScore),
                                    FleetMetricsHelper.round2(profitScore),
                                    FleetMetricsHelper.round2(fuelScore),
                                    FleetMetricsHelper.round2(utilScore),
                                    FleetMetricsHelper.round2(maintSafetyScore),
                                    FleetMetricsHelper.round2(driverScore)
                            ),
                            est.effectiveKmPerLiter(),
                            est.efficiencySource(),
                            est.estimatedFuelLiters(),
                            est.estimatedFuelCost(),
                            tripExpenses,
                            est.estimatedTollCost(),
                            est.estimatedDriverAllowance(),
                            est.estimatedOtherCost(),
                            est.estimatedTotalCost(),
                            revenue.setScale(2, RoundingMode.HALF_UP),
                            expectedProfit,
                            marginPct,
                            est.estimatedCo2Kg(),
                            rc.riskScore,
                            explanations,
                            warnings
                    )
            ));
        }

        scored.sort(Comparator
                .comparingDouble((ScoredItem s) -> s.totalScore).reversed()
                .thenComparing(s -> s.expectedProfit, Comparator.reverseOrder())
                .thenComparing(s -> s.estimatedTotalCost)
                .thenComparingDouble(s -> -s.driverSafety));

        List<RecommendationCandidate> ranked = new ArrayList<>(scored.size());
        for (int i = 0; i < scored.size(); i++) {
            RecommendationCandidate c = scored.get(i).candidate;
            ranked.add(new RecommendationCandidate(
                    i + 1,
                    c.vehicleId(), c.registrationNumber(), c.vehicleName(), c.vehicleType(), c.fuelType(),
                    c.maximumLoadCapacity(), c.utilizationPercent(),
                    c.driverId(), c.driverName(), c.licenseCategory(), c.driverSafetyScore(),
                    c.recommendationScore(), c.scoreBreakdown(),
                    c.effectiveKmPerLiter(), c.efficiencySource(),
                    c.estimatedFuelLiters(), c.estimatedFuelCost(), c.estimatedTripExpenses(),
                    c.estimatedTollCost(), c.estimatedDriverAllowance(), c.estimatedOtherCost(),
                    c.estimatedTotalCost(), c.expectedRevenue(), c.expectedProfit(), c.profitMarginPercent(),
                    c.estimatedCo2Kg(), c.vehicleRiskScore(), c.explanations(), c.warnings()
            ));
        }
        return ranked;
    }

    private double normalizeLowerBetter(double val, double min, double max) {
        if (Math.abs(max - min) < 0.001) return 100.0;
        return 40.0 + ((max - val) / (max - min)) * 60.0;
    }

    private double normalizeHigherBetter(double val, double min, double max) {
        if (Math.abs(max - min) < 0.001) return 100.0;
        return 40.0 + ((val - min) / (max - min)) * 60.0;
    }

    private double computeProfitScore(double profitVal, double marginPct, double minProfit, double maxProfit, BigDecimal revenue) {
        if (revenue.compareTo(BigDecimal.ZERO) <= 0) {
            return normalizeHigherBetter(profitVal, minProfit, maxProfit);
        }
        double relative = normalizeHigherBetter(profitVal, minProfit, maxProfit);
        if (profitVal <= 0) {
            return Math.min(35.0, relative * 0.4);
        }
        double marginBonus = FleetMetricsHelper.clamp(marginPct, 0.0, 100.0);
        return (relative * 0.7) + (marginBonus * 0.3);
    }

    private double computeUtilizationScore(double utilizationPct) {
        if (utilizationPct >= 65.0 && utilizationPct <= 95.0) {
            return 100.0;
        }
        if (utilizationPct < 65.0) {
            return 35.0 + (utilizationPct / 65.0) * 65.0;
        }
        // 95..100% is tight payload headroom -> slight 5-point cushion deduction
        return 95.0;
    }

    private List<String> buildExplanations(
            Vehicle v,
            Driver d,
            FleetMetricsHelper.TripCostEstimate est,
            double utilizationPct,
            BigDecimal expectedProfit,
            double marginPct,
            double riskScore,
            long daysToExpiry
    ) {
        List<String> list = new ArrayList<>();
        list.add(String.format("Fuel efficiency: %.1f km/L (%s, %s)",
                est.effectiveKmPerLiter(), v.getFuelType(), est.efficiencySource().toLowerCase().replace('_', ' ')));
        list.add(String.format("Payload utilization: %.1f%% of %.0f kg capacity",
                utilizationPct, v.getMaximumLoadCapacity()));
        list.add(String.format("Financials: ₹%.0f est. cost, ₹%.0f profit (%.1f%% margin)",
                est.estimatedTotalCost().doubleValue(), expectedProfit.doubleValue(), marginPct));
        list.add(String.format("Safety & condition: driver score %d/100, vehicle risk %.0f/100",
                d.getSafetyScore(), riskScore));
        if (daysToExpiry > config.getLicenseWarningDays()) {
            list.add("Driver compliance verified (license valid for " + daysToExpiry + " days)");
        }
        return list;
    }

    private List<String> buildCandidateWarnings(
            Vehicle v,
            Driver d,
            BigDecimal expectedProfit,
            double riskScore,
            long daysToExpiry
    ) {
        List<String> warnings = new ArrayList<>();
        if (expectedProfit.compareTo(BigDecimal.ZERO) <= 0) {
            warnings.add("Trip estimated to be unprofitable with this combination");
        }
        if (daysToExpiry <= config.getLicenseWarningDays()) {
            warnings.add("Driver " + d.getName() + " license expires in " + daysToExpiry + " days");
        }
        if (riskScore >= 60.0) {
            warnings.add("Vehicle " + v.getRegistrationNumber() + " has elevated maintenance risk (" + riskScore + "/100)");
        }
        return warnings;
    }

    private Map<String, Double> resolveWeights(
            OptimizationObjective objective,
            DispatchRecommendationRequest.ScoringWeights custom
    ) {
        Map<String, Double> map = new LinkedHashMap<>();
        if (custom != null && hasAnyWeight(custom)) {
            double c = nonNeg(custom.cost());
            double p = nonNeg(custom.profit());
            double f = nonNeg(custom.fuelEfficiency());
            double u = nonNeg(custom.utilization());
            double r = nonNeg(custom.maintenanceRisk());
            double d = nonNeg(custom.driverEligibility());
            double sum = c + p + f + u + r + d;
            if (sum > 0) {
                map.put("cost", FleetMetricsHelper.round2(c / sum));
                map.put("profit", FleetMetricsHelper.round2(p / sum));
                map.put("fuelEfficiency", FleetMetricsHelper.round2(f / sum));
                map.put("utilization", FleetMetricsHelper.round2(u / sum));
                map.put("maintenanceRisk", FleetMetricsHelper.round2(r / sum));
                map.put("driverEligibility", FleetMetricsHelper.round2(d / sum));
                return map;
            }
        }

        switch (objective) {
            case LOWEST_COST -> {
                map.put("cost", 0.45);
                map.put("profit", 0.15);
                map.put("fuelEfficiency", 0.15);
                map.put("utilization", 0.10);
                map.put("maintenanceRisk", 0.08);
                map.put("driverEligibility", 0.07);
            }
            case HIGHEST_PROFIT -> {
                map.put("cost", 0.15);
                map.put("profit", 0.45);
                map.put("fuelEfficiency", 0.10);
                map.put("utilization", 0.15);
                map.put("maintenanceRisk", 0.08);
                map.put("driverEligibility", 0.07);
            }
            case BEST_FUEL_EFFICIENCY -> {
                map.put("cost", 0.15);
                map.put("profit", 0.10);
                map.put("fuelEfficiency", 0.45);
                map.put("utilization", 0.15);
                map.put("maintenanceRisk", 0.08);
                map.put("driverEligibility", 0.07);
            }
            case LOWEST_RISK -> {
                map.put("cost", 0.08);
                map.put("profit", 0.07);
                map.put("fuelEfficiency", 0.10);
                map.put("utilization", 0.10);
                map.put("maintenanceRisk", 0.35);
                map.put("driverEligibility", 0.30);
            }
            default -> {
                map.put("cost", 0.20);
                map.put("profit", 0.25);
                map.put("fuelEfficiency", 0.15);
                map.put("utilization", 0.15);
                map.put("maintenanceRisk", 0.15);
                map.put("driverEligibility", 0.10);
            }
        }
        return map;
    }

    private boolean hasAnyWeight(DispatchRecommendationRequest.ScoringWeights w) {
        return w.cost() != null || w.profit() != null || w.fuelEfficiency() != null
                || w.utilization() != null || w.maintenanceRisk() != null || w.driverEligibility() != null;
    }

    private double nonNeg(Double v) {
        return v == null || v < 0 ? 0.0 : v;
    }

    private record RawCandidate(
            Vehicle vehicle,
            Driver driver,
            FleetMetricsHelper.TripCostEstimate estimate,
            double riskScore
    ) {}

    private record ScoredItem(
            double totalScore,
            BigDecimal expectedProfit,
            BigDecimal estimatedTotalCost,
            double driverSafety,
            RecommendationCandidate candidate
    ) {}
}

