package org.example.backend.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.FuelLog;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.repository.FuelLogRepository;
import org.example.backend.repository.TripRepository;
import org.example.backend.repository.VehicleRepository;
import org.example.backend.service.FuelLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class FuelLogServiceImpl implements FuelLogService {

    private final FuelLogRepository fuelLogRepository;
    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;

    @Override
    public FuelLog saveFuelLog(FuelLog fuelLog) {
        Vehicle vehicle = resolveVehicle(fuelLog);
        fuelLog.setVehicle(vehicle);

        if (fuelLog.getTrip() != null && fuelLog.getTrip().getTripId() != null) {
            Trip trip = tripRepository.findById(fuelLog.getTrip().getTripId())
                    .orElseThrow(
                            () -> new RuntimeException("Trip not found with id: " + fuelLog.getTrip().getTripId()));
            fuelLog.setTrip(trip);
        } else {
            fuelLog.setTrip(null);
        }

        if (fuelLog.getFuelConsumed() == null && fuelLog.getOdometerReading() != null) {
            List<FuelLog> existing = fuelLogRepository.findByVehicleOrderByFuelDateAscOdometerReadingAsc(vehicle);
            existing.stream()
                    .filter(f -> f.getOdometerReading() != null
                            && f.getOdometerReading() < fuelLog.getOdometerReading())
                    .max(Comparator.comparing(FuelLog::getOdometerReading))
                    .ifPresent(prev -> fuelLog.setFuelConsumed(
                            Math.round((fuelLog.getOdometerReading() - prev.getOdometerReading()) * 100.0) / 100.0));
        }

        if (fuelLog.getOdometerReading() != null
                && (vehicle.getCurrentOdometer() == null
                        || fuelLog.getOdometerReading() > vehicle.getCurrentOdometer())) {
            vehicle.setCurrentOdometer(fuelLog.getOdometerReading());
            vehicleRepository.save(vehicle);
        }

        return fuelLogRepository.save(fuelLog);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FuelLog> getAllFuelLogs() {
        return fuelLogRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public FuelLog getFuelLogById(Long fuelLogId) {
        return fuelLogRepository.findById(fuelLogId)
                .orElseThrow(() -> new RuntimeException("Fuel Log not found with id: " + fuelLogId));
    }

    @Override
    public FuelLog updateFuelLog(Long fuelLogId, FuelLog fuelLog) {
        FuelLog existingFuelLog = getFuelLogById(fuelLogId);

        if (fuelLog.getVehicle() != null && fuelLog.getVehicle().getVehicleId() != null) {
            existingFuelLog.setVehicle(resolveVehicle(fuelLog));
        }
        existingFuelLog.setFuelDate(fuelLog.getFuelDate());
        existingFuelLog.setLiters(fuelLog.getLiters());
        existingFuelLog.setCost(fuelLog.getCost());
        existingFuelLog.setOdometerReading(fuelLog.getOdometerReading());
        existingFuelLog.setRemarks(fuelLog.getRemarks());
        if (fuelLog.getFuelConsumed() != null) {
            existingFuelLog.setFuelConsumed(fuelLog.getFuelConsumed());
        }

        return fuelLogRepository.save(existingFuelLog);
    }

    @Override
    public void deleteFuelLog(Long fuelLogId) {
        FuelLog fuelLog = getFuelLogById(fuelLogId);
        fuelLogRepository.delete(fuelLog);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FuelLog> getFuelLogsByVehicle(Vehicle vehicle) {
        return fuelLogRepository.findByVehicle(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FuelLog> getFuelLogsBetweenDates(LocalDate start, LocalDate end) {
        return fuelLogRepository.findByFuelDateBetween(start, end);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getTotalFuelCost(Long vehicleId) {
        return fuelLogRepository.getTotalFuelCost(vehicleId);
    }

    private Vehicle resolveVehicle(FuelLog fuelLog) {
        if (fuelLog.getVehicle() == null || fuelLog.getVehicle().getVehicleId() == null) {
            throw new RuntimeException("Vehicle is required for fuel log.");
        }
        return vehicleRepository.findById(fuelLog.getVehicle().getVehicleId())
                .orElseThrow(() -> new RuntimeException(
                        "Vehicle not found with id: " + fuelLog.getVehicle().getVehicleId()));
    }
}
