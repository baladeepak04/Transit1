package org.example.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ProfitabilityDtos {
    private ProfitabilityDtos() {}

    public record TripProfitabilityDto(
            Long tripId,
            String route,
            String source,
            String destination,
            String status,
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            Long driverId,
            String driverName,
            double distanceKm,
            BigDecimal revenue,
            BigDecimal actualFuelCost,
            BigDecimal actualTollExpenses,
            BigDecimal actualDriverExpenses,
            BigDecimal actualOtherExpenses,
            BigDecimal actualRecordedCost,
            BigDecimal estimatedFuelCost,
            BigDecimal estimatedTollCost,
            BigDecimal estimatedDriverExpenses,
            BigDecimal estimatedOtherExpenses,
            BigDecimal estimatedTotalCost,
            BigDecimal effectiveTotalCost,
            boolean usingEstimatedCost,
            BigDecimal profitOrLoss,
            BigDecimal estimatedProfit,
            double profitMarginPercent,
            BigDecimal costPerKm,
            BigDecimal revenuePerKm,
            BigDecimal profitPerKm,
            double estimatedCo2Kg,
            LocalDateTime tripDate
    ) {}

    public record RouteProfitabilityDto(
            String route,
            int tripCount,
            double totalDistanceKm,
            BigDecimal totalRevenue,
            BigDecimal totalCost,
            BigDecimal totalProfit,
            double avgMarginPercent,
            BigDecimal profitPerKm
    ) {}

    public record VehicleProfitabilityDto(
            Long vehicleId,
            String registrationNumber,
            String vehicleName,
            String vehicleType,
            String fuelType,
            int tripCount,
            double totalDistanceKm,
            BigDecimal totalRevenue,
            BigDecimal tripOperatingCost,
            BigDecimal maintenanceCost,
            BigDecimal netProfit,
            BigDecimal profitPerKm,
            double avgKmPerLiter
    ) {}

    public record TrendPointDto(
            String period,
            BigDecimal revenue,
            BigDecimal fuelCost,
            BigDecimal otherExpenses,
            BigDecimal maintenanceCost,
            BigDecimal totalCost,
            BigDecimal profit,
            int tripCount
    ) {}

    public record FleetProfitabilityAnalyticsDto(
            int totalTripsAnalyzed,
            int completedTripsCount,
            int lossMakingTripsCount,
            BigDecimal totalRevenue,
            BigDecimal totalFuelCost,
            BigDecimal totalTripExpenses,
            BigDecimal totalMaintenanceCost,
            BigDecimal totalOperatingCost,
            BigDecimal netProfit,
            double overallMarginPercent,
            BigDecimal avgProfitPerKm,
            List<TripProfitabilityDto> tripBreakdowns,
            List<RouteProfitabilityDto> mostProfitableRoutes,
            List<RouteProfitabilityDto> leastProfitableRoutes,
            List<VehicleProfitabilityDto> vehiclePerformance,
            List<TripProfitabilityDto> lossMakingTrips,
            List<TrendPointDto> trends
    ) {}

    public record DashboardOverviewDto(
            long totalVehicles,
            long availableVehicles,
            long onTripVehicles,
            long inShopVehicles,
            long retiredVehicles,
            long activeTrips,
            long draftTrips,
            long completedTrips,
            double fleetUtilizationPercent,
            BigDecimal totalRevenue,
            BigDecimal totalOperatingExpenses,
            BigDecimal netProfit,
            double overallMarginPercent,
            double avgFleetFuelEfficiencyKmPerL,
            double totalEstimatedCo2Kg,
            double avgCo2GramsPerKm,
            long activeMaintenanceCount,
            long maintenanceAlertsCount,
            long complianceAlertsCount,
            long operationalRiskAlertsCount
    ) {}
}

