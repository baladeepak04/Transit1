package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.RouteAndEcoDtos.*;
import org.example.backend.entity.FuelLog;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.TripStatus;
import org.example.backend.repository.FuelLogRepository;
import org.example.backend.repository.TripRepository;
import org.example.backend.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EcoFleetAnalyticsService {

    private final VehicleRepository vehicleRepository;
    private final FuelLogRepository fuelLogRepository;
    private final TripRepository tripRepository;
    private final FleetMetricsHelper metricsHelper;
    private final OperationalConfigProperties config;

    public EcoFleetAnalyticsResponse getEcoAnalytics() {
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<Trip> allTrips = tripRepository.findAll().stream()
                .filter(t -> t.getStatus() == TripStatus.COMPLETED || t.getStatus() == TripStatus.DISPATCHED)
                .toList();

        List<VehicleEcoMetricDto> vehicleMetrics = new ArrayList<>();
        double totalFuelLiters = 0.0;
        double totalDistKm = 0.0;
        double totalCo2Kg = 0.0;

        for (Vehicle v : vehicles) {
            List<FuelLog> logs = fuelLogRepository.findByVehicle(v);
            FleetMetricsHelper.FuelEfficiencyResult eff = metricsHelper.resolveFuelEfficiency(v, logs);
            double emissionFactor = metricsHelper.emissionFactorKgPerLiter(v);

            double vehDist = allTrips.stream()
                    .filter(t -> t.getVehicle() != null && v.getVehicleId().equals(t.getVehicle().getVehicleId()))
                    .mapToDouble(t -> t.getActualDistance() != null && t.getActualDistance() > 0
                            ? t.getActualDistance()
                            : (t.getPlannedDistance() != null ? t.getPlannedDistance() : 0.0))
                    .sum();

            double loggedFuel = logs.stream()
                    .mapToDouble(f -> f.getLiters() != null ? f.getLiters() : 0.0)
                    .sum();

            double effectiveFuelLiters = loggedFuel > 0
                    ? loggedFuel
                    : (eff.kmPerLiter() > 0 ? vehDist / eff.kmPerLiter() : 0.0);

            double loggedDistFromFuel = logs.stream()
                    .mapToDouble(f -> f.getFuelConsumed() != null ? f.getFuelConsumed() : 0.0)
                    .sum();
            double effectiveDist = Math.max(vehDist, loggedDistFromFuel);

            double co2Kg = FleetMetricsHelper.round2(effectiveFuelLiters * emissionFactor);
            double co2GramsPerKm = effectiveDist > 0
                    ? FleetMetricsHelper.round2((co2Kg * 1000.0) / effectiveDist)
                    : FleetMetricsHelper.round2(eff.kmPerLiter() > 0 ? (emissionFactor * 1000.0) / eff.kmPerLiter() : 0.0);

            BigDecimal fuelCostPerKm = eff.kmPerLiter() > 0
                    ? BigDecimal.valueOf(config.getDefaultFuelPricePerLiter() / eff.kmPerLiter()).setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            totalFuelLiters += effectiveFuelLiters;
            totalDistKm += effectiveDist;
            totalCo2Kg += co2Kg;

            vehicleMetrics.add(new VehicleEcoMetricDto(
                    v.getVehicleId(),
                    v.getRegistrationNumber(),
                    v.getVehicleName(),
                    v.getVehicleType(),
                    v.getFuelType(),
                    eff.kmPerLiter(),
                    eff.source(),
                    emissionFactor,
                    FleetMetricsHelper.round2(effectiveFuelLiters),
                    FleetMetricsHelper.round2(effectiveDist),
                    co2Kg,
                    co2GramsPerKm,
                    fuelCostPerKm
            ));
        }

        vehicleMetrics.sort(Comparator.comparingDouble(VehicleEcoMetricDto::co2GramsPerKm));

        double avgCo2GramsPerKm = totalDistKm > 0
                ? FleetMetricsHelper.round2((totalCo2Kg * 1000.0) / totalDistKm)
                : 0.0;
        double avgCo2PerTrip = !allTrips.isEmpty()
                ? FleetMetricsHelper.round2(totalCo2Kg / allTrips.size())
                : 0.0;
        double avgFleetKmPerL = totalFuelLiters > 0
                ? FleetMetricsHelper.round2(totalDistKm / totalFuelLiters)
                : vehicleMetrics.stream().mapToDouble(VehicleEcoMetricDto::effectiveKmPerLiter).average().orElse(0.0);

        EcoComparisonHighlight savings = computeSavingsOpportunity(vehicleMetrics);

        Map<String, Double> factors = new LinkedHashMap<>();
        factors.put("DIESEL", config.getDieselEmissionKgPerLiter());
        factors.put("PETROL", config.getPetrolEmissionKgPerLiter());
        factors.put("CNG", config.getCngEmissionKgPerLiter());
        factors.put("ELECTRIC", config.getElectricEmissionKgPerLiter());

        return new EcoFleetAnalyticsResponse(
                true,
                "CO₂ figures are estimates calculated from fuel consumption and fuel-type emission factors (Diesel 2.68 kg/L, Petrol 2.31 kg/L, CNG 1.96 kg/L, Electric 0.0 kg/L tailpipe).",
                factors,
                FleetMetricsHelper.round2(totalFuelLiters),
                FleetMetricsHelper.round2(totalDistKm),
                FleetMetricsHelper.round2(totalCo2Kg),
                avgCo2GramsPerKm,
                avgCo2PerTrip,
                FleetMetricsHelper.round2(avgFleetKmPerL),
                savings,
                vehicleMetrics
        );
    }

    private EcoComparisonHighlight computeSavingsOpportunity(List<VehicleEcoMetricDto> metrics) {
        if (metrics.size() < 2) {
            return null;
        }
        VehicleEcoMetricDto best = metrics.get(0);
        VehicleEcoMetricDto highestEmitter = metrics.get(metrics.size() - 1);
        double refKm = 300.0;

        double bestFuel = best.effectiveKmPerLiter() > 0 ? refKm / best.effectiveKmPerLiter() : 0.0;
        double worstFuel = highestEmitter.effectiveKmPerLiter() > 0 ? refKm / highestEmitter.effectiveKmPerLiter() : 0.0;
        double fuelSaved = FleetMetricsHelper.round2(Math.max(0.0, worstFuel - bestFuel));
        BigDecimal costSaved = BigDecimal.valueOf(fuelSaved * config.getDefaultFuelPricePerLiter())
                .setScale(2, RoundingMode.HALF_UP);
        double co2Best = bestFuel * best.emissionFactorKgPerL();
        double co2Worst = worstFuel * highestEmitter.emissionFactorKgPerL();
        double co2Saved = FleetMetricsHelper.round2(Math.max(0.0, co2Worst - co2Best));

        String summary = String.format(
                "Assigning %s (%s, %.1f km/L) instead of %s (%s, %.1f km/L) on a %.0f km haul saves ~%.1f L fuel (₹%.0f) and ~%.1f kg CO₂.",
                best.registrationNumber(), best.fuelType(), best.effectiveKmPerLiter(),
                highestEmitter.registrationNumber(), highestEmitter.fuelType(), highestEmitter.effectiveKmPerLiter(),
                refKm, fuelSaved, costSaved.doubleValue(), co2Saved
        );

        return new EcoComparisonHighlight(
                best.registrationNumber() + " (" + best.vehicleName() + ")",
                highestEmitter.registrationNumber() + " (" + highestEmitter.vehicleName() + ")",
                refKm,
                fuelSaved,
                costSaved,
                co2Saved,
                summary
        );
    }
}

