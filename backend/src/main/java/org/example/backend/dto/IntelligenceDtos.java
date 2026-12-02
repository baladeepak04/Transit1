package org.example.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class IntelligenceDtos {
    private IntelligenceDtos() {}

    public record MaintenanceAlertDto(
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            String alertType,
            String severity,
            String title,
            String explanation,
            String recommendedAction,
            double currentOdometer,
            double kmSinceLastService,
            double serviceIntervalKm,
            double riskScore
    ) {}

    public record VehicleHealthSummaryDto(
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            String vehicleType,
            String status,
            double currentOdometer,
            double lastServiceOdometer,
            LocalDate lastServiceDate,
            double serviceIntervalKm,
            double kmUntilNextService,
            double observedKmPerLiter,
            double efficiencyChangePercent,
            long maintenanceCount,
            BigDecimal totalMaintenanceCost,
            double riskScore,
            String healthStatus,
            List<MaintenanceAlertDto> alerts
    ) {}

    public record MaintenanceIntelligenceResponse(
            int totalVehicles,
            int healthyCount,
            int attentionNeededCount,
            int criticalCount,
            List<MaintenanceAlertDto> alerts,
            List<VehicleHealthSummaryDto> vehicleHealthSummaries
    ) {}

    public record OperationalAlertDto(
            String id,
            String category,
            String severity,
            String title,
            String detail,
            String entityType,
            Long entityId,
            String actionHint
    ) {}

    public record OperationalAlertsResponse(
            int totalAlerts,
            int criticalCount,
            int warningCount,
            List<OperationalAlertDto> alerts
    ) {}
}

