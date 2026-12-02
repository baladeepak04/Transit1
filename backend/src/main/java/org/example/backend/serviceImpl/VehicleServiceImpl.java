package org.example.backend.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.VehicleRepository;
import org.example.backend.service.VehicleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class VehicleServiceImpl implements VehicleService {

    private final VehicleRepository vehicleRepository;

    @Override
    public Vehicle saveVehicle(Vehicle vehicle) {
        if (vehicleRepository.existsByRegistrationNumber(vehicle.getRegistrationNumber())) {
            throw new RuntimeException("Vehicle with this registration number already exists.");
        }
        return vehicleRepository.save(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getAllVehicles() {
        return vehicleRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Vehicle getVehicleById(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new RuntimeException("Vehicle not found with id: " + vehicleId));
    }

    @Override
    public Vehicle updateVehicle(Long vehicleId, Vehicle vehicle) {
        Vehicle existingVehicle = getVehicleById(vehicleId);

        if (!existingVehicle.getRegistrationNumber().equalsIgnoreCase(vehicle.getRegistrationNumber())
                && vehicleRepository.existsByRegistrationNumber(vehicle.getRegistrationNumber())) {
            throw new RuntimeException("Vehicle with this registration number already exists.");
        }

        existingVehicle.setRegistrationNumber(vehicle.getRegistrationNumber());
        existingVehicle.setVehicleName(vehicle.getVehicleName());
        existingVehicle.setVehicleModel(vehicle.getVehicleModel());
        existingVehicle.setVehicleType(vehicle.getVehicleType());
        existingVehicle.setMaximumLoadCapacity(vehicle.getMaximumLoadCapacity());
        existingVehicle.setCurrentOdometer(vehicle.getCurrentOdometer());
        existingVehicle.setAcquisitionCost(vehicle.getAcquisitionCost());
        if (vehicle.getStatus() != null) {
            existingVehicle.setStatus(vehicle.getStatus());
        }
        existingVehicle.setRegion(vehicle.getRegion());
        if (vehicle.getFuelType() != null) {
            existingVehicle.setFuelType(vehicle.getFuelType());
        }
        if (vehicle.getExpectedFuelEfficiencyKmPerL() != null) {
            existingVehicle.setExpectedFuelEfficiencyKmPerL(vehicle.getExpectedFuelEfficiencyKmPerL());
        }
        if (vehicle.getServiceIntervalKm() != null) {
            existingVehicle.setServiceIntervalKm(vehicle.getServiceIntervalKm());
        }
        if (vehicle.getLastServiceOdometer() != null) {
            existingVehicle.setLastServiceOdometer(vehicle.getLastServiceOdometer());
        }
        if (vehicle.getLastServiceDate() != null) {
            existingVehicle.setLastServiceDate(vehicle.getLastServiceDate());
        }
        if (vehicle.getEmissionFactorKgPerL() != null) {
            existingVehicle.setEmissionFactorKgPerL(vehicle.getEmissionFactorKgPerL());
        }

        return vehicleRepository.save(existingVehicle);
    }

    @Override
    public void deleteVehicle(Long vehicleId) {
        Vehicle vehicle = getVehicleById(vehicleId);
        if (vehicle.getStatus() == VehicleStatus.ON_TRIP) {
            throw new RuntimeException("Cannot delete a vehicle currently on a trip.");
        }
        vehicleRepository.delete(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public Vehicle getVehicleByRegistrationNumber(String registrationNumber) {
        return vehicleRepository.findByRegistrationNumber(registrationNumber)
                .orElseThrow(() -> new RuntimeException(
                        "Vehicle not found with registration number: " + registrationNumber));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByRegistrationNumber(String registrationNumber) {
        return vehicleRepository.existsByRegistrationNumber(registrationNumber);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByStatus(VehicleStatus status) {
        return vehicleRepository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByRegion(String region) {
        return vehicleRepository.findByRegion(region);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByType(String vehicleType) {
        return vehicleRepository.findByVehicleType(vehicleType);
    }

    @Override
    @Transactional(readOnly = true)
    public long countVehiclesByStatus(VehicleStatus status) {
        return vehicleRepository.countByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public long countVehiclesByType(String vehicleType) {
        return vehicleRepository.countByVehicleType(vehicleType);
    }

    @Override
    @Transactional(readOnly = true)
    public long countVehiclesByRegion(String region) {
        return vehicleRepository.countByRegion(region);
    }
}
