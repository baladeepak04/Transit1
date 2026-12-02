package org.example.backend.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.dto.IntelligenceDtos.MaintenanceIntelligenceResponse;
import org.example.backend.dto.IntelligenceDtos.OperationalAlertsResponse;
import org.example.backend.service.MaintenanceIntelligenceService;
import org.example.backend.service.OperationalAlertService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AlertsController {

    private final MaintenanceIntelligenceService maintenanceIntelligenceService;
    private final OperationalAlertService operationalAlertService;

    @GetMapping("/maintenance/intelligence")
    public MaintenanceIntelligenceResponse getMaintenanceIntelligence() {
        return maintenanceIntelligenceService.analyzeFleetMaintenance();
    }

    @GetMapping("/alerts")
    public OperationalAlertsResponse getOperationalAlerts() {
        return operationalAlertService.getOperationalAlerts();
    }
}

