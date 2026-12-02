package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.IntelligenceDtos.*;
import org.example.backend.entity.FuelLog;
import org.example.backend.entity.MaintenanceLog;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.MaintenanceStatus;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.FuelLogRepository;
import org.example.backend.repository.MaintenanceLogRepository;
import org.example.backend.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MaintenanceIntelligenceService {

    private final VehicleRepository vehicleRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final FuelLogRepository fuelLogRepository;
    private final FleetMetricsHelper metricsHelper;
    private final OperationalConfigProperties config;

    public MaintenanceIntelligenceResponse analyzeFleetMaintenance() {
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<MaintenanceAlertDto> allAlerts = new ArrayList<>();
        List<VehicleHealthSummaryDto> summaries = new ArrayList<>();

        int healthy = 0;
        int attention = 0;
        int critical = 0;

        for (Vehicle v : vehicles) {
            List<MaintenanceLog> logs = maintenanceLogRepository.findByVehicleVehicleIdOrderByStartDateDesc(v.getVehicleId());
            List<FuelLog> fuelLogs = fuelLogRepository.findByVehicleOrderByFuelDateAscOdometerReadingAsc(v);

            double currentOdo = v.getCurrentOdometer() != null ? v.getCurrentOdometer() : 0.0;
            double lastServiceOdo = v.getLastServiceOdometer() != null ? v.getLastServiceOdometer() : 0.0;
            double interval = v.getServiceIntervalKm() != null && v.getServiceIntervalKm() > 0
                    ? v.getServiceIntervalKm()
                    : config.getDefaultServiceIntervalKm();
            double kmSinceService = Math.max(0.0, currentOdo - lastServiceOdo);
            double kmUntilNext = interval - kmSinceService;

            double riskScore = metricsHelper.computeVehicleRiskScore(v, logs);
            FleetMetricsHelper.FuelEfficiencyResult eff = metricsHelper.resolveFuelEfficiency(v, fuelLogs);
            double effChangePct = computeFuelEfficiencyTrendPercent(fuelLogs);

            BigDecimal totalMaintCost = logs.stream()
                    .map(m -> m.getCost() != null ? m.getCost() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            List<MaintenanceAlertDto> vehicleAlerts = evaluateVehicleRules(
                    v, logs, currentOdo, kmSinceService, interval, kmUntilNext, effChangePct, riskScore
            );
            allAlerts.addAll(vehicleAlerts);

            boolean hasCrit = vehicleAlerts.stream().anyMatch(a -> "CRITICAL".equals(a.severity()));
            boolean hasWarn = vehicleAlerts.stream().anyMatch(a -> "WARNING".equals(a.severity()));
            String healthStatus;
            if (hasCrit || v.getStatus() == VehicleStatus.IN_SHOP) {
                healthStatus = "CRITICAL";
                critical++;
            } else if (hasWarn) {
                healthStatus = "ATTENTION";
                attention++;
            } else {
                healthStatus = "HEALTHY";
                healthy++;
            }

            summaries.add(new VehicleHealthSummaryDto(
                    v.getVehicleId(),
                    v.getRegistrationNumber(),
                    v.getVehicleName(),
                    v.getVehicleType(),
                    v.getStatus().name(),
                    currentOdo,
                    lastServiceOdo,
                    v.getLastServiceDate(),
                    interval,
                    FleetMetricsHelper.round2(kmUntilNext),
                    eff.kmPerLiter(),
                    effChangePct,
                    logs.size(),
                    totalMaintCost,
                    riskScore,
                    healthStatus,
                    vehicleAlerts
            ));
        }

        allAlerts.sort(Comparator.comparingInt((MaintenanceAlertDto a) -> severityRank(a.severity()))
                .thenComparingDouble(a -> -a.riskScore()));
        summaries.sort(Comparator.comparingDouble(VehicleHealthSummaryDto::riskScore).reversed());

        return new MaintenanceIntelligenceResponse(
                vehicles.size(),
                healthy,
                attention,
                critical,
                allAlerts,
                summaries
        );
    }

    private List<MaintenanceAlertDto> evaluateVehicleRules(
            Vehicle v,
            List<MaintenanceLog> logs,
            double currentOdo,
            double kmSinceService,
            double interval,
            double kmUntilNext,
            double effChangePct,
            double riskScore
    ) {
        List<MaintenanceAlertDto> alerts = new ArrayList<>();

        boolean hasActive = logs.stream().anyMatch(m -> m.getStatus() == MaintenanceStatus.ACTIVE)
                || v.getStatus() == VehicleStatus.IN_SHOP;
        if (hasActive) {
            alerts.add(new MaintenanceAlertDto(
                    v.getVehicleId(), v.getRegistrationNumber(), v.getVehicleName(),
                    "ACTIVE_MAINTENANCE", "CRITICAL",
                    "Vehicle currently in maintenance",
                    v.getRegistrationNumber() + " has an active shop/maintenance work order and is blocked from dispatch.",
                    "Complete maintenance inspection and close the active work order before dispatch.",
                    currentOdo, kmSinceService, interval, riskScore
            ));
        }

        if (kmUntilNext <= 0) {
            alerts.add(new MaintenanceAlertDto(
                    v.getVehicleId(), v.getRegistrationNumber(), v.getVehicleName(),
                    "MAINTENANCE_OVERDUE", "CRITICAL",
                    "Periodic service overdue",
                    String.format("Odometer has covered %.0f km since last service (interval: %.0f km; overdue by %.0f km).",
                            kmSinceService, interval, Math.abs(kmUntilNext)),
                    "Schedule preventive maintenance immediately before assigning long-haul trips.",
                    currentOdo, kmSinceService, interval, riskScore
            ));
        } else if (kmUntilNext <= config.getMaintenanceDueSoonKm()) {
            alerts.add(new MaintenanceAlertDto(
                    v.getVehicleId(), v.getRegistrationNumber(), v.getVehicleName(),
                    "SERVICE_DUE_SOON", "WARNING",
                    "Service due soon",
                    String.format("Only %.0f km remaining before %.0f km service interval (current odometer %.0f km).",
                            kmUntilNext, interval, currentOdo),
                    "Plan upcoming service window within the next 1-2 regional trips.",
                    currentOdo, kmSinceService, interval, riskScore
            ));
        }

        if (v.getLastServiceDate() != null) {
            long daysSinceService = ChronoUnit.DAYS.between(v.getLastServiceDate(), LocalDate.now());
            if (daysSinceService > 180) {
                alerts.add(new MaintenanceAlertDto(
                        v.getVehicleId(), v.getRegistrationNumber(), v.getVehicleName(),
                        "INSPECTION_OVERDUE_TIME", "WARNING",
                        "Vehicle requires time-based inspection",
                        String.format("Last recorded service was %d days ago (%s), exceeding the 180-day inspection threshold.",
                                daysSinceService, v.getLastServiceDate()),
                        "Perform safety & fluid inspection.",
                        currentOdo, kmSinceService, interval, riskScore
                ));
            }
        }

        long recentCount = logs.stream()
                .filter(m -> m.getStartDate() != null && !m.getStartDate().isBefore(LocalDate.now().minusDays(90)))
                .count();
        if (recentCount >= 3 || logs.size() >= 5) {
            alerts.add(new MaintenanceAlertDto(
                    v.getVehicleId(), v.getRegistrationNumber(), v.getVehicleName(),
                    "FREQUENT_MAINTENANCE", "WARNING",
                    "Frequent maintenance issues detected",
                    String.format("%d service incidents in last 90 days (%d total logged) — recurring reliability concern.",
                            recentCount, logs.size()),
                    "Review root-cause repair history and consider fleet replacement or deep diagnostic.",
                    currentOdo, kmSinceService, interval, riskScore
            ));
        }

        if (effChangePct <= -12.0) {
            alerts.add(new MaintenanceAlertDto(
                    v.getVehicleId(), v.getRegistrationNumber(), v.getVehicleName(),
                    "FUEL_EFFICIENCY_DECLINING", "WARNING",
                    "Fuel efficiency declining",
                    String.format("Recent fuel efficiency dropped by %.1f%% compared to earlier baseline logs.",
                            Math.abs(effChangePct)),
                    "Inspect air filter, fuel injectors, and tire pressure.",
                    currentOdo, kmSinceService, interval, riskScore
            ));
        }

        return alerts;
    }

    /**
     * Compares average km/L in the latter half of fuel logs vs the earlier half.
     * Negative value indicates declining efficiency.
     */
    private double computeFuelEfficiencyTrendPercent(List<FuelLog> sortedLogs) {
        List<Double> efficiencies = sortedLogs.stream()
                .filter(f -> f.getFuelConsumed() != null && f.getFuelConsumed() > 0 && f.getLiters() != null && f.getLiters() > 0)
                .map(f -> f.getFuelConsumed() / f.getLiters())
                .toList();
        if (efficiencies.size() < 2) {
            return 0.0;
        }
        int mid = efficiencies.size() / 2;
        double earlyAvg = efficiencies.subList(0, mid).stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double recentAvg = efficiencies.subList(mid, efficiencies.size()).stream().mapToDouble(Double::doubleValue).average().orElse(0);
        if (earlyAvg <= 0) return 0.0;
        return FleetMetricsHelper.round2(((recentAvg - earlyAvg) / earlyAvg) * 100.0);
    }

    private int severityRank(String s) {
        return switch (s) {
            case "CRITICAL" -> 0;
            case "WARNING" -> 1;
            default -> 2;
        };
    }
}

