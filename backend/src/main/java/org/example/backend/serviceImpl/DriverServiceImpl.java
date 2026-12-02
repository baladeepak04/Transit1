package org.example.backend.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.Driver;
import org.example.backend.enums.DriverStatus;
import org.example.backend.repository.DriverRepository;
import org.example.backend.service.AuditLogService;
import org.example.backend.service.DriverService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class DriverServiceImpl implements DriverService {

    private final DriverRepository driverRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Override
    public Driver saveDriver(Driver driver) {
        if (driverRepository.existsByLicenseNumber(driver.getLicenseNumber())) {
            throw new RuntimeException("License number already exists.");
        }
        Driver saved = driverRepository.save(driver);
        if (auditLogService != null) {
            auditLogService.record("DRIVER_CREATED", "DRIVER", saved.getDriverId(),
                    "Added driver " + saved.getName() + " (" + saved.getLicenseCategory() + ")");
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Driver> getAllDrivers() {
        return driverRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Driver getDriverById(Long driverId) {
        return driverRepository.findById(driverId)
                .orElseThrow(() -> new RuntimeException("Driver not found with id : " + driverId));
    }

    @Override
    public Driver updateDriver(Long driverId, Driver driver) {
        Driver existingDriver = getDriverById(driverId);

        if (!existingDriver.getLicenseNumber().equalsIgnoreCase(driver.getLicenseNumber())
                && driverRepository.existsByLicenseNumber(driver.getLicenseNumber())) {
            throw new RuntimeException("License number already exists.");
        }

        existingDriver.setName(driver.getName());
        existingDriver.setLicenseNumber(driver.getLicenseNumber());
        existingDriver.setLicenseCategory(driver.getLicenseCategory());
        existingDriver.setLicenseExpiryDate(driver.getLicenseExpiryDate());
        existingDriver.setContactNumber(driver.getContactNumber());
        existingDriver.setSafetyScore(driver.getSafetyScore());
        if (driver.getStatus() != null) {
            existingDriver.setStatus(driver.getStatus());
        }
        existingDriver.setAllowedVehicleTypes(driver.getAllowedVehicleTypes());
        existingDriver.setMaxDailyDistanceKm(driver.getMaxDailyDistanceKm());
        existingDriver.setRestrictions(driver.getRestrictions());

        Driver saved = driverRepository.save(existingDriver);
        if (auditLogService != null) {
            auditLogService.record("DRIVER_UPDATED", "DRIVER", saved.getDriverId(),
                    "Updated driver " + saved.getName() + " (status: " + saved.getStatus() + ", safety: " + saved.getSafetyScore() + ")");
        }
        return saved;
    }

    @Override
    public void deleteDriver(Long driverId) {
        Driver driver = getDriverById(driverId);
        if (driver.getStatus() == DriverStatus.ON_TRIP) {
            throw new RuntimeException("Cannot delete a driver currently on a trip.");
        }
        driverRepository.delete(driver);
    }

    @Override
    @Transactional(readOnly = true)
    public Driver getDriverByLicenseNumber(String licenseNumber) {
        return driverRepository.findByLicenseNumber(licenseNumber)
                .orElseThrow(() -> new RuntimeException("Driver not found."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Driver> getDriversByStatus(DriverStatus status) {
        return driverRepository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Driver> getExpiredLicenses(LocalDate date) {
        return driverRepository.findByLicenseExpiryDateBefore(date);
    }

    @Override
    @Transactional(readOnly = true)
    public long countDriversByStatus(DriverStatus status) {
        return driverRepository.countByStatus(status);
    }
}
