package org.example.backend.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.MaintenanceLog;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.MaintenanceStatus;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.MaintenanceLogRepository;
import org.example.backend.repository.VehicleRepository;
import org.example.backend.service.AuditLogService;
import org.example.backend.service.MaintenanceLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class MaintenanceLogServiceImpl implements MaintenanceLogService {

    private final MaintenanceLogRepository maintenanceLogRepository;
    private final VehicleRepository vehicleRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    private void audit(String action, Long entityId, String summary) {
        if (auditLogService != null) {
            auditLogService.record(action, "MAINTENANCE", entityId, summary);
        }
    }

    @Override
    public MaintenanceLog saveMaintenanceLog(MaintenanceLog maintenanceLog) {
        Vehicle vehicle = resolveVehicle(maintenanceLog);
        maintenanceLog.setVehicle(vehicle);

        if (maintenanceLog.getStatus() == null) {
            maintenanceLog.setStatus(MaintenanceStatus.ACTIVE);
        }
        if (maintenanceLog.getOdometerAtService() == null) {
            maintenanceLog.setOdometerAtService(vehicle.getCurrentOdometer());
        }

        if (maintenanceLog.getStatus() == MaintenanceStatus.ACTIVE) {
            if (vehicle.getStatus() == VehicleStatus.ON_TRIP) {
                throw new RuntimeException("Cannot put vehicle into maintenance while it is ON_TRIP.");
            }
            vehicle.setStatus(VehicleStatus.IN_SHOP);
            vehicleRepository.save(vehicle);
        } else if (maintenanceLog.getStatus() == MaintenanceStatus.COMPLETED) {
            updateVehicleAfterCompletedService(vehicle, maintenanceLog);
        }

        MaintenanceLog saved = maintenanceLogRepository.save(maintenanceLog);
        audit(
                saved.getStatus() == MaintenanceStatus.COMPLETED ? "MAINTENANCE_COMPLETED" : "MAINTENANCE_OPENED",
                saved.getMaintenanceId(),
                vehicle.getRegistrationNumber() + " · " + saved.getMaintenanceType() + " (" + saved.getIssue() + ")"
        );
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaintenanceLog> getAllMaintenanceLogs() {
        return maintenanceLogRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public MaintenanceLog getMaintenanceLogById(Long maintenanceId) {
        return maintenanceLogRepository.findById(maintenanceId)
                .orElseThrow(() -> new RuntimeException("Maintenance Log not found with id: " + maintenanceId));
    }

    @Override
    public MaintenanceLog updateMaintenanceLog(Long maintenanceId, MaintenanceLog maintenanceLog) {
        MaintenanceLog existingLog = getMaintenanceLogById(maintenanceId);
        Vehicle vehicle = maintenanceLog.getVehicle() != null && maintenanceLog.getVehicle().getVehicleId() != null
                ? resolveVehicle(maintenanceLog)
                : existingLog.getVehicle();

        existingLog.setVehicle(vehicle);
        existingLog.setMaintenanceType(maintenanceLog.getMaintenanceType());
        existingLog.setIssue(maintenanceLog.getIssue());
        existingLog.setDescription(maintenanceLog.getDescription());
        existingLog.setCost(maintenanceLog.getCost());
        existingLog.setStartDate(maintenanceLog.getStartDate());
        existingLog.setEndDate(maintenanceLog.getEndDate());
        if (maintenanceLog.getOdometerAtService() != null) {
            existingLog.setOdometerAtService(maintenanceLog.getOdometerAtService());
        }

        MaintenanceStatus targetStatus = maintenanceLog.getStatus() != null
                ? maintenanceLog.getStatus()
                : existingLog.getStatus();
        existingLog.setStatus(targetStatus);

        MaintenanceLog saved = maintenanceLogRepository.save(existingLog);

        if (targetStatus == MaintenanceStatus.COMPLETED) {
            if (saved.getEndDate() == null) {
                saved.setEndDate(LocalDate.now());
                saved = maintenanceLogRepository.save(saved);
            }
            updateVehicleAfterCompletedService(vehicle, saved);
            audit("MAINTENANCE_COMPLETED", saved.getMaintenanceId(),
                    "Completed service on " + vehicle.getRegistrationNumber() + " · " + saved.getMaintenanceType());
        } else if (targetStatus == MaintenanceStatus.ACTIVE && vehicle.getStatus() != VehicleStatus.ON_TRIP) {
            vehicle.setStatus(VehicleStatus.IN_SHOP);
            vehicleRepository.save(vehicle);
        }

        return saved;
    }

    @Override
    public void deleteMaintenanceLog(Long maintenanceId) {
        MaintenanceLog maintenanceLog = getMaintenanceLogById(maintenanceId);
        Vehicle vehicle = maintenanceLog.getVehicle();
        maintenanceLogRepository.delete(maintenanceLog);
        if (vehicle != null && vehicle.getStatus() == VehicleStatus.IN_SHOP
                && !maintenanceLogRepository.existsByVehicleVehicleIdAndStatus(vehicle.getVehicleId(), MaintenanceStatus.ACTIVE)) {
            vehicle.setStatus(VehicleStatus.AVAILABLE);
            vehicleRepository.save(vehicle);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaintenanceLog> getMaintenanceLogsByVehicle(Vehicle vehicle) {
        return maintenanceLogRepository.findByVehicle(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaintenanceLog> getMaintenanceLogsByStatus(MaintenanceStatus status) {
        return maintenanceLogRepository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaintenanceLog> getMaintenanceLogsByVehicleAndStatus(Vehicle vehicle, MaintenanceStatus status) {
        return maintenanceLogRepository.findByVehicleAndStatus(vehicle, status);
    }

    @Override
    @Transactional(readOnly = true)
    public long countMaintenanceByStatus(MaintenanceStatus status) {
        return maintenanceLogRepository.countByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getTotalMaintenanceCost(Long vehicleId) {
        return maintenanceLogRepository.getTotalMaintenanceCost(vehicleId);
    }

    private void updateVehicleAfterCompletedService(Vehicle vehicle, MaintenanceLog log) {
        if (log.getOdometerAtService() != null) {
            vehicle.setLastServiceOdometer(log.getOdometerAtService());
        } else if (vehicle.getCurrentOdometer() != null) {
            vehicle.setLastServiceOdometer(vehicle.getCurrentOdometer());
        }
        vehicle.setLastServiceDate(log.getEndDate() != null ? log.getEndDate() : LocalDate.now());

        boolean hasOtherActive = maintenanceLogRepository
                .findByVehicleAndStatus(vehicle, MaintenanceStatus.ACTIVE)
                .stream()
                .anyMatch(m -> !m.getMaintenanceId().equals(log.getMaintenanceId()));
        if (!hasOtherActive && vehicle.getStatus() == VehicleStatus.IN_SHOP) {
            vehicle.setStatus(VehicleStatus.AVAILABLE);
        }
        vehicleRepository.save(vehicle);
    }

    private Vehicle resolveVehicle(MaintenanceLog log) {
        if (log.getVehicle() == null || log.getVehicle().getVehicleId() == null) {
            throw new RuntimeException("Vehicle is required for maintenance log.");
        }
        return vehicleRepository.findById(log.getVehicle().getVehicleId())
                .orElseThrow(() -> new RuntimeException("Vehicle not found with id: " + log.getVehicle().getVehicleId()));
    }
}
