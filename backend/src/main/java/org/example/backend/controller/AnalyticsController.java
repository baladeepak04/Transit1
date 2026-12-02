package org.example.backend.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.dto.IntelligenceDtos.MaintenanceIntelligenceResponse;
import org.example.backend.dto.IntelligenceDtos.OperationalAlertsResponse;
import org.example.backend.dto.ProfitabilityDtos.*;
import org.example.backend.dto.RouteAndEcoDtos.EcoFleetAnalyticsResponse;
import org.example.backend.enums.MaintenanceStatus;
import org.example.backend.enums.TripStatus;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.MaintenanceLogRepository;
import org.example.backend.repository.TripRepository;
import org.example.backend.repository.VehicleRepository;
import org.example.backend.service.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final TripProfitabilityService profitabilityService;
    private final EcoFleetAnalyticsService ecoFleetAnalyticsService;
    private final MaintenanceIntelligenceService maintenanceIntelligenceService;
    private final OperationalAlertService operationalAlertService;
    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;

    @GetMapping("/profitability")
    public FleetProfitabilityAnalyticsDto getProfitability(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long vehicleId
    ) {
        return profitabilityService.getFleetProfitabilityAnalytics(startDate, endDate, vehicleId);
    }

    @GetMapping("/trips/{tripId}/profitability")
    public TripProfitabilityDto getTripProfitability(@PathVariable Long tripId) {
        return profitabilityService.calculateTripProfitability(tripId);
    }

    @GetMapping("/trips/profitability")
    public List<TripProfitabilityDto> getAllTripProfitability(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long vehicleId
    ) {
        return profitabilityService.getAllTripProfitabilities(startDate, endDate, vehicleId);
    }

    @GetMapping("/eco")
    public EcoFleetAnalyticsResponse getEcoAnalytics() {
        return ecoFleetAnalyticsService.getEcoAnalytics();
    }

    @GetMapping("/dashboard")
    public DashboardOverviewDto getDashboardOverview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        long totalVeh = vehicleRepository.count();
        long availVeh = vehicleRepository.countByStatus(VehicleStatus.AVAILABLE);
        long onTripVeh = vehicleRepository.countByStatus(VehicleStatus.ON_TRIP);
        long inShopVeh = vehicleRepository.countByStatus(VehicleStatus.IN_SHOP);
        long retiredVeh = vehicleRepository.countByStatus(VehicleStatus.RETIRED);

        long activeTrips = tripRepository.countByStatus(TripStatus.DISPATCHED);
        long draftTrips = tripRepository.countByStatus(TripStatus.DRAFT);
        long completedTrips = tripRepository.countByStatus(TripStatus.COMPLETED);

        long activeOperable = Math.max(0, totalVeh - retiredVeh);
        double utilization = activeOperable > 0
                ? FleetMetricsHelper.round2((onTripVeh * 100.0) / activeOperable)
                : 0.0;

        FleetProfitabilityAnalyticsDto prof = profitabilityService.getFleetProfitabilityAnalytics(startDate, endDate, null);
        EcoFleetAnalyticsResponse eco = ecoFleetAnalyticsService.getEcoAnalytics();
        MaintenanceIntelligenceResponse maint = maintenanceIntelligenceService.analyzeFleetMaintenance();
        OperationalAlertsResponse alerts = operationalAlertService.getOperationalAlerts();

        long activeMaint = maintenanceLogRepository.countByStatus(MaintenanceStatus.ACTIVE);
        long complianceAlerts = alerts.alerts().stream()
                .filter(a -> "DRIVER_COMPLIANCE".equals(a.category()))
                .count();

        return new DashboardOverviewDto(
                totalVeh,
                availVeh,
                onTripVeh,
                inShopVeh,
                retiredVeh,
                activeTrips,
                draftTrips,
                completedTrips,
                utilization,
                prof.totalRevenue(),
                prof.totalOperatingCost(),
                prof.netProfit(),
                prof.overallMarginPercent(),
                eco.avgFleetKmPerLiter(),
                eco.totalEstimatedCo2Kg(),
                eco.avgCo2GramsPerKm(),
                activeMaint,
                maint.alerts().size(),
                complianceAlerts,
                alerts.totalAlerts()
        );
    }
}

