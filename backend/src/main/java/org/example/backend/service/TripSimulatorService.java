package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.dto.SimulatorDtos.*;
import org.example.backend.entity.FuelLog;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.FuelLogRepository;
import org.example.backend.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TripSimulatorService {

    private final VehicleRepository vehicleRepository;
    private final FuelLogRepository fuelLogRepository;
    private final FleetMetricsHelper metricsHelper;

    public SimulationComparisonResponse simulate(SimulationRequest request) {
        List<ScenarioResult> results = new ArrayList<>();
        ScenarioResult baseline = null;

        for (ScenarioInput input : request.scenarios()) {
            Vehicle vehicle = vehicleRepository.findById(input.vehicleId())
                    .orElseThrow(() -> new RuntimeException("Vehicle not found with id: " + input.vehicleId()));

            List<FuelLog> fuelLogs = fuelLogRepository.findByVehicle(vehicle);
            FleetMetricsHelper.TripCostEstimate est = metricsHelper.estimateTripCosts(
                    vehicle,
                    input.plannedDistanceKm(),
                    input.cargoWeightKg(),
                    input.fuelPricePerLiter(),
                    fuelLogs
            );

            BigDecimal revenue = input.expectedRevenue().setScale(2, RoundingMode.HALF_UP);
            BigDecimal profit = revenue.subtract(est.estimatedTotalCost()).setScale(2, RoundingMode.HALF_UP);
            double marginPct = revenue.compareTo(BigDecimal.ZERO) > 0
                    ? FleetMetricsHelper.round2((profit.doubleValue() / revenue.doubleValue()) * 100.0)
                    : 0.0;
            BigDecimal costPerKm = input.plannedDistanceKm() > 0
                    ? est.estimatedTotalCost().divide(BigDecimal.valueOf(input.plannedDistanceKm()), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            double maxCap = vehicle.getMaximumLoadCapacity() != null ? vehicle.getMaximumLoadCapacity() : 0.0;
            double utilPct = maxCap > 0
                    ? FleetMetricsHelper.round2((input.cargoWeightKg() / maxCap) * 100.0)
                    : 0.0;
            boolean capOk = maxCap >= input.cargoWeightKg();

            List<String> warnings = new ArrayList<>();
            if (!capOk) {
                warnings.add(String.format("Cargo (%.0f kg) exceeds vehicle capacity (%.0f kg)", input.cargoWeightKg(), maxCap));
            }
            if (vehicle.getStatus() != VehicleStatus.AVAILABLE) {
                warnings.add("Vehicle is currently " + vehicle.getStatus() + " (simulation still calculated)");
            }
            if (profit.compareTo(BigDecimal.ZERO) <= 0) {
                warnings.add("Projected loss or break-even scenario");
            }

            BigDecimal costDelta = baseline == null
                    ? BigDecimal.ZERO
                    : est.estimatedTotalCost().subtract(baseline.estimatedTotalCost()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal profitDelta = baseline == null
                    ? BigDecimal.ZERO
                    : profit.subtract(baseline.expectedProfit()).setScale(2, RoundingMode.HALF_UP);
            double co2Delta = baseline == null
                    ? 0.0
                    : FleetMetricsHelper.round2(est.estimatedCo2Kg() - baseline.estimatedCo2Kg());

            ScenarioResult result = new ScenarioResult(
                    input.scenarioName(),
                    input.routeLabel(),
                    vehicle.getVehicleId(),
                    vehicle.getRegistrationNumber(),
                    vehicle.getVehicleName(),
                    vehicle.getVehicleType(),
                    vehicle.getFuelType(),
                    input.plannedDistanceKm(),
                    input.cargoWeightKg(),
                    input.fuelPricePerLiter(),
                    utilPct,
                    est.effectiveKmPerLiter(),
                    est.efficiencySource(),
                    est.estimatedFuelLiters(),
                    est.estimatedFuelCost(),
                    est.estimatedTollCost(),
                    est.estimatedDriverAllowance(),
                    est.estimatedOtherCost(),
                    est.estimatedTotalCost(),
                    revenue,
                    profit,
                    marginPct,
                    costPerKm,
                    est.estimatedCo2Kg(),
                    costDelta,
                    profitDelta,
                    co2Delta,
                    capOk,
                    warnings,
                    true
            );
            if (baseline == null) {
                baseline = result;
            }
            results.add(result);
        }

        String bestProfit = results.stream()
                .max(Comparator.comparing(ScenarioResult::expectedProfit))
                .map(ScenarioResult::scenarioName)
                .orElse(null);
        String lowestCost = results.stream()
                .min(Comparator.comparing(ScenarioResult::estimatedTotalCost))
                .map(ScenarioResult::scenarioName)
                .orElse(null);
        String lowestCo2 = results.stream()
                .min(Comparator.comparingDouble(ScenarioResult::estimatedCo2Kg))
                .map(ScenarioResult::scenarioName)
                .orElse(null);

        return new SimulationComparisonResponse(
                false,
                "All scenario figures are pre-dispatch estimates computed from live vehicle efficiency data and are not saved as trips.",
                bestProfit,
                lowestCost,
                lowestCo2,
                results
        );
    }
}

