package org.example.backend.repository;

import org.example.backend.entity.Expense;
import org.example.backend.entity.Trip;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.ExpenseType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {
    List<Expense> findByVehicle(Vehicle vehicle);

    List<Expense> findByTrip(Trip trip);

    List<Expense> findByTripTripId(Long tripId);

    List<Expense> findByExpenseType(ExpenseType expenseType);

    List<Expense> findByExpenseDateBetween(LocalDate start, LocalDate end);

    @Query("""
            SELECT COALESCE(SUM(e.amount),0)
            FROM Expense e
            WHERE e.vehicle.vehicleId=:vehicleId
            """)
    BigDecimal getTotalExpense(@Param("vehicleId") Long vehicleId);

    @Query("""
            SELECT COALESCE(SUM(e.amount),0)
            FROM Expense e
            WHERE e.trip.tripId=:tripId
            """)
    BigDecimal getTotalExpenseForTrip(@Param("tripId") Long tripId);
}
