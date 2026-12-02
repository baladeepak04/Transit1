package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.entity.FuelLog;
import org.example.backend.entity.MaintenanceLog;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.MaintenanceStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/**
 * Shared deterministic calculations for vehicle fuel efficiency,
 * emission factors, maintenance risk, and trip cost estimation.
 */
@Component
@RequiredArgsConstructor
public class FleetMetricsHelper {

    private final OperationalConfigProperties config;

    /**
     * Resolves a vehicle's effective fuel efficiency (km/L) using actual historical
     * fuel logs first, then the configured vehicle baseline, and finally a
     * deterministic fallback based on vehicle type & capacity.
     */
    public FuelEfficiencyResult resolveFuelEfficiency(Vehicle vehicle, List<FuelLog> vehicleFuelLogs) {
        if (vehicleFuelLogs != null && vehicleFuelLogs.size() >= 2) {
            List<FuelLog> sorted = vehicleFuelLogs.stream()
                    .filter(f -> f.getOdometerReading() != null && f.getLiters() != null && f.getLiters() > 0)
                    .sorted(Comparator.comparing(FuelLog::getOdometerReading))
                    .toList();
            if (sorted.size() >= 2) {
                double firstOdo = sorted.get(0).getOdometerReading();
                double lastOdo = sorted.get(sorted.size() - 1).getOdometerReading();
                double totalLitersAfterFirst = sorted.stream()
                        .skip(1)
                        .mapToDouble(FuelLog::getLiters)
                        .sum();
                double distance = lastOdo - firstOdo;
                if (distance > 10 && totalLitersAfterFirst > 0) {
                    double observed = clamp(distance / totalLitersAfterFirst, 2.0, 30.0);
                    return new FuelEfficiencyResult(round2(observed), "ACTUAL_FUEL_LOGS");
                }
            }
        }

        if (vehicleFuelLogs != null && !vehicleFuelLogs.isEmpty()) {
            double totalDist = vehicleFuelLogs.stream()
                    .filter(f -> f.getFuelConsumed() != null && f.getFuelConsumed() > 0 && f.getLiters() != null && f.getLiters() > 0)
                    .mapToDouble(FuelLog::getFuelConsumed)
                    .sum();
            double totalL = vehicleFuelLogs.stream()
                    .filter(f -> f.getFuelConsumed() != null && f.getFuelConsumed() > 0 && f.getLiters() != null && f.getLiters() > 0)
                    .mapToDouble(FuelLog::getLiters)
                    .sum();
            if (totalDist > 0 && totalL > 0) {
                return new FuelEfficiencyResult(round2(clamp(totalDist / totalL, 2.0, 30.0)), "ACTUAL_FUEL_LOGS");
            }
        }

        if (vehicle.getExpectedFuelEfficiencyKmPerL() != null && vehicle.getExpectedFuelEfficiencyKmPerL() > 0) {
            return new FuelEfficiencyResult(round2(vehicle.getExpectedFuelEfficiencyKmPerL()), "VEHICLE_SPEC");
        }

        return new FuelEfficiencyResult(defaultEfficiencyByTypeAndCapacity(vehicle), "TYPE_BASELINE");
    }

    private double defaultEfficiencyByTypeAndCapacity(Vehicle vehicle) {
        String type = vehicle.getVehicleType() == null ? "" : vehicle.getVehicleType().toLowerCase();
        double cap = vehicle.getMaximumLoadCapacity() != null ? vehicle.getMaximumLoadCapacity() : 3000.0;
        if (type.contains("mini") || type.contains("van") || cap <= 1500) return 14.0;
        if (type.contains("lcv") || cap <= 4500) return 10.5;
        if (type.contains("mcv") || cap <= 10000) return 7.5;
        if (type.contains("hgv") || type.contains("trailer") || type.contains("heavy") || cap > 10000) return 4.5;
        return 8.0;
    }

    /**
     * Adjusts baseline km/L for load factor (heavier loads slightly increase fuel burn up to ~12%).
     */
    public double loadAdjustedEfficiency(double baseKmPerL, double cargoWeightKg, double maxCapacityKg) {
        if (baseKmPerL <= 0) return 8.0;
        double loadRatio = maxCapacityKg > 0 ? clamp(cargoWeightKg / maxCapacityKg, 0.0, 1.0) : 0.5;
        // At 0% load -> 1.03x efficiency; at 100% load -> 0.90x efficiency
        double multiplier = 1.03 - (0.13 * loadRatio);
        return round2(Math.max(1.5, baseKmPerL * multiplier));
    }

    public double emissionFactorKgPerLiter(Vehicle vehicle) {
        if (vehicle.getEmissionFactorKgPerL() != null && vehicle.getEmissionFactorKgPerL() >= 0) {
            return vehicle.getEmissionFactorKgPerL();
        }
        String fuel = vehicle.getFuelType() == null ? "DIESEL" : vehicle.getFuelType().toUpperCase();
        return switch (fuel) {
            case "PETROL", "GASOLINE" -> config.getPetrolEmissionKgPerLiter();
            case "CNG" -> config.getCngEmissionKgPerLiter();
            case "ELECTRIC", "EV" -> config.getElectricEmissionKgPerLiter();
            default -> config.getDieselEmissionKgPerLiter();
        };
    }

    /**
     * Computes a 0..100 maintenance risk score (higher = riskier) from service intervals,
     * active/historical maintenance logs, and odometer wear.
     */
    public double computeVehicleRiskScore(Vehicle vehicle, List<MaintenanceLog> logs) {
        double interval = vehicle.getServiceIntervalKm() != null && vehicle.getServiceIntervalKm() > 0
                ? vehicle.getServiceIntervalKm()
                : config.getDefaultServiceIntervalKm();
        double lastServiceOdo = vehicle.getLastServiceOdometer() != null ? vehicle.getLastServiceOdometer() : 0.0;
        double currentOdo = vehicle.getCurrentOdometer() != null ? vehicle.getCurrentOdometer() : 0.0;
        double kmSinceService = Math.max(0.0, currentOdo - lastServiceOdo);

        double intervalRatio = kmSinceService / interval;
        double intervalRisk = clamp(intervalRatio * 55.0, 0.0, 65.0);

        long activeCount = logs == null ? 0 : logs.stream().filter(m -> m.getStatus() == MaintenanceStatus.ACTIVE).count();
        long totalLogs = logs == null ? 0 : logs.size();
        double frequencyRisk = clamp(totalLogs * 6.0 + activeCount * 35.0, 0.0, 35.0);

        return round2(clamp(intervalRisk + frequencyRisk, 0.0, 100.0));
    }

    public TripCostEstimate estimateTripCosts(
            Vehicle vehicle,
            double distanceKm,
            double cargoWeightKg,
            double fuelPricePerLiter,
            List<FuelLog> vehicleFuelLogs
    ) {
        FuelEfficiencyResult eff = resolveFuelEfficiency(vehicle, vehicleFuelLogs);
        double adjustedKmPerL = loadAdjustedEfficiency(eff.kmPerLiter(), cargoWeightKg, vehicle.getMaximumLoadCapacity());
        boolean isElectric = "ELECTRIC".equalsIgnoreCase(vehicle.getFuelType()) || "EV".equalsIgnoreCase(vehicle.getFuelType());
        double fuelLiters = isElectric ? 0.0 : round2(distanceKm / adjustedKmPerL);

        BigDecimal fuelCost = isElectric
                ? BigDecimal.valueOf(distanceKm * 2.2).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(fuelLiters * fuelPricePerLiter).setScale(2, RoundingMode.HALF_UP);

        BigDecimal tollCost = BigDecimal.valueOf(distanceKm * config.getDefaultTollPerKm()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal driverAllowance = BigDecimal.valueOf(distanceKm * config.getDefaultDriverAllowancePerKm()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal otherCost = BigDecimal.valueOf(config.getDefaultOtherCostPerTrip()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCost = fuelCost.add(tollCost).add(driverAllowance).add(otherCost).setScale(2, RoundingMode.HALF_UP);

        double co2Kg = round2(fuelLiters * emissionFactorKgPerLiter(vehicle));

        return new TripCostEstimate(
                adjustedKmPerL,
                eff.source(),
                fuelLiters,
                fuelCost,
                tollCost,
                driverAllowance,
                otherCost,
                totalCost,
                co2Kg
        );
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    public record FuelEfficiencyResult(double kmPerLiter, String source) {}

    public record TripCostEstimate(
            double effectiveKmPerLiter,
            String efficiencySource,
            double estimatedFuelLiters,
            BigDecimal estimatedFuelCost,
            BigDecimal estimatedTollCost,
            BigDecimal estimatedDriverAllowance,
            BigDecimal estimatedOtherCost,
            BigDecimal estimatedTotalCost,
            double estimatedCo2Kg
    ) {}
}

