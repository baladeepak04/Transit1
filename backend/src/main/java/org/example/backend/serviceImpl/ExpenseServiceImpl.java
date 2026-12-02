package org.example.backend.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.Expense;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.ExpenseType;
import org.example.backend.repository.ExpenseRepository;
import org.example.backend.repository.TripRepository;
import org.example.backend.repository.VehicleRepository;
import org.example.backend.service.ExpenseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ExpenseServiceImpl implements ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;

    @Override
    public Expense saveExpense(Expense expense) {
        Vehicle vehicle = resolveVehicle(expense);
        expense.setVehicle(vehicle);

        if (expense.getTrip() != null && expense.getTrip().getTripId() != null) {
            Trip trip = tripRepository.findById(expense.getTrip().getTripId())
                    .orElseThrow(() -> new RuntimeException("Trip not found with id: " + expense.getTrip().getTripId()));
            expense.setTrip(trip);
        } else {
            expense.setTrip(null);
        }

        return expenseRepository.save(expense);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Expense> getAllExpenses() {
        return expenseRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Expense getExpenseById(Long expenseId) {
        return expenseRepository.findById(expenseId)
                .orElseThrow(() -> new RuntimeException("Expense not found with id: " + expenseId));
    }

    @Override
    public Expense updateExpense(Long expenseId, Expense expense) {
        Expense existingExpense = getExpenseById(expenseId);

        if (expense.getVehicle() != null && expense.getVehicle().getVehicleId() != null) {
            existingExpense.setVehicle(resolveVehicle(expense));
        }
        if (expense.getTrip() != null && expense.getTrip().getTripId() != null) {
            Trip trip = tripRepository.findById(expense.getTrip().getTripId())
                    .orElseThrow(() -> new RuntimeException("Trip not found with id: " + expense.getTrip().getTripId()));
            existingExpense.setTrip(trip);
        }
        existingExpense.setExpenseType(expense.getExpenseType());
        existingExpense.setAmount(expense.getAmount());
        existingExpense.setExpenseDate(expense.getExpenseDate());
        existingExpense.setDescription(expense.getDescription());

        return expenseRepository.save(existingExpense);
    }

    @Override
    public void deleteExpense(Long expenseId) {
        Expense expense = getExpenseById(expenseId);
        expenseRepository.delete(expense);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Expense> getExpensesByVehicle(Vehicle vehicle) {
        return expenseRepository.findByVehicle(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Expense> getExpensesByType(ExpenseType expenseType) {
        return expenseRepository.findByExpenseType(expenseType);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Expense> getExpensesBetweenDates(LocalDate start, LocalDate end) {
        return expenseRepository.findByExpenseDateBetween(start, end);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getTotalExpense(Long vehicleId) {
        return expenseRepository.getTotalExpense(vehicleId);
    }

    private Vehicle resolveVehicle(Expense expense) {
        if (expense.getVehicle() == null || expense.getVehicle().getVehicleId() == null) {
            throw new RuntimeException("Vehicle is required for expense.");
        }
        return vehicleRepository.findById(expense.getVehicle().getVehicleId())
                .orElseThrow(() -> new RuntimeException("Vehicle not found with id: " + expense.getVehicle().getVehicleId()));
    }
}
