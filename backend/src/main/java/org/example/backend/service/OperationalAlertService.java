package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.IntelligenceDtos.*;
import org.example.backend.dto.ProfitabilityDtos.TripProfitabilityDto;
import org.example.backend.entity.Driver;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.DriverStatus;
import org.example.backend.enums.TripStatus;
import org.example.backend.repository.DriverRepository;
import org.example.backend.repository.TripRepository;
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
public class OperationalAlertService {

    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;
    private final MaintenanceIntelligenceService maintenanceIntelligenceService;
    private final TripProfitabilityService profitabilityService;
    private final OperationalConfigProperties config;

    public OperationalAlertsResponse getOperationalAlerts() {
        List<OperationalAlertDto> alerts = new ArrayList<>();
        LocalDate today = LocalDate.now();

        // 1. Driver compliance alerts
        for (Driver d : driverRepository.findAll()) {
            if (d.getLicenseExpiryDate() != null) {
                long days = ChronoUnit.DAYS.between(today, d.getLicenseExpiryDate());
                if (days < 0) {
                    alerts.add(new OperationalAlertDto(
                            "DRV-EXP-" + d.getDriverId(),
                            "DRIVER_COMPLIANCE",
                            "CRITICAL",
                            "Driver license expired — " + d.getName(),
                            "License " + d.getLicenseNumber() + " expired on " + d.getLicenseExpiryDate() + ". Blocked from dispatch.",
                            "DRIVER",
                            d.getDriverId(),
                            "Renew license before assigning trips"
                    ));
                } else if (days <= config.getLicenseWarningDays()) {
                    alerts.add(new OperationalAlertDto(
                            "DRV-WARN-" + d.getDriverId(),
                            "DRIVER_COMPLIANCE",
                            "WARNING",
                            "Driver license expiring soon — " + d.getName(),
                            "License " + d.getLicenseNumber() + " expires in " + days + " day(s) (" + d.getLicenseExpiryDate() + ").",
                            "DRIVER",
                            d.getDriverId(),
                            "Schedule license renewal"
                    ));
                }
            }
            if (d.getStatus() == DriverStatus.SUSPENDED) {
                alerts.add(new OperationalAlertDto(
                        "DRV-SUSP-" + d.getDriverId(),
                        "DRIVER_COMPLIANCE",
                        "CRITICAL",
                        "Driver suspended — " + d.getName(),
                        "Driver status is SUSPENDED and cannot be assigned to active trips.",
                        "DRIVER",
                        d.getDriverId(),
                        "Review safety compliance record"
                ));
            }
        }

        // 2. Maintenance intelligence alerts
        MaintenanceIntelligenceResponse maint = maintenanceIntelligenceService.analyzeFleetMaintenance();
        for (MaintenanceAlertDto ma : maint.alerts()) {
            alerts.add(new OperationalAlertDto(
                    "MAINT-" + ma.alertType() + "-" + ma.vehicleId(),
                    "MAINTENANCE",
                    ma.severity(),
                    ma.title() + " — " + ma.registrationNumber(),
                    ma.explanation(),
                    "VEHICLE",
                    ma.vehicleId(),
                    ma.recommendedAction()
            ));
        }

        // 3. Trip risk & profitability alerts (for active/draft trips)
        for (Trip t : tripRepository.findAll()) {
            if (t.getStatus() == TripStatus.CANCELLED) continue;
            Vehicle v = t.getVehicle();
            Driver d = t.getDriver();

            if (t.getStatus() == TripStatus.DRAFT && v != null && t.getCargoWeight() > v.getMaximumLoadCapacity()) {
                alerts.add(new OperationalAlertDto(
                        "TRIP-CAP-" + t.getTripId(),
                        "DISPATCH_RISK",
                        "CRITICAL",
                        "Capacity exceeded on Draft Trip #" + t.getTripId(),
                        String.format("Cargo %.0f kg exceeds %s capacity (%.0f kg).",
                                t.getCargoWeight(), v.getRegistrationNumber(), v.getMaximumLoadCapacity()),
                        "TRIP",
                        t.getTripId(),
                        "Reassign a higher-capacity vehicle"
                ));
            }

            if (t.getStatus() == TripStatus.DRAFT && d != null && d.getLicenseExpiryDate() != null) {
                LocalDate depDate = t.getPlannedDepartureDate() != null
                        ? t.getPlannedDepartureDate().toLocalDate()
                        : today;
                if (d.getLicenseExpiryDate().isBefore(depDate)) {
                    alerts.add(new OperationalAlertDto(
                            "TRIP-LIC-" + t.getTripId(),
                            "DISPATCH_RISK",
                            "CRITICAL",
                            "Driver license invalid for Draft Trip #" + t.getTripId(),
                            d.getName() + "'s license expires on " + d.getLicenseExpiryDate() + " before departure.",
                            "TRIP",
                            t.getTripId(),
                            "Assign an eligible driver"
                    ));
                }
            }

            TripProfitabilityDto prof = profitabilityService.calculateTripProfitability(t.getTripId());
            if (prof.profitOrLoss().compareTo(BigDecimal.ZERO) < 0) {
                alerts.add(new OperationalAlertDto(
                        "TRIP-LOSS-" + t.getTripId(),
                        "PROFITABILITY",
                        "WARNING",
                        "Unprofitable trip #" + t.getTripId() + " (" + prof.route() + ")",
                        String.format("Projected/actual loss of ₹%.0f (Revenue ₹%.0f vs Cost ₹%.0f).",
                                Math.abs(prof.profitOrLoss().doubleValue()),
                                prof.revenue().doubleValue(),
                                prof.effectiveTotalCost().doubleValue()),
                        "TRIP",
                        t.getTripId(),
                        "Renegotiate freight rate or optimize vehicle selection"
                ));
            }
            if (prof.revenue().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal fuelRef = prof.actualFuelCost().compareTo(BigDecimal.ZERO) > 0
                        ? prof.actualFuelCost()
                        : prof.estimatedFuelCost();
                double fuelShare = fuelRef.doubleValue() / prof.revenue().doubleValue();
                if (fuelShare > 0.55) {
                    alerts.add(new OperationalAlertDto(
                            "TRIP-FUEL-" + t.getTripId(),
                            "COST_RISK",
                            "WARNING",
                            "High fuel cost share on Trip #" + t.getTripId(),
                            String.format("Fuel consumes %.0f%% of trip revenue on %s.", fuelShare * 100.0, prof.route()),
                            "TRIP",
                            t.getTripId(),
                            "Evaluate higher-efficiency or CNG vehicle"
                    ));
                }
            }
        }

        alerts.sort(Comparator.comparingInt(a -> "CRITICAL".equals(a.severity()) ? 0 : 1));
        int crit = (int) alerts.stream().filter(a -> "CRITICAL".equals(a.severity())).count();
        int warn = (int) alerts.stream().filter(a -> "WARNING".equals(a.severity())).count();

        return new OperationalAlertsResponse(alerts.size(), crit, warn, alerts);
    }
}

