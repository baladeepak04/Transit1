package org.example.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record TripCompletionRequest(
        @Positive(message = "Actual distance must be greater than zero")
        Double actualDistance,

        @Positive(message = "Final odometer must be positive")
        Double finalOdometer,

        @DecimalMin(value = "0.0", inclusive = true, message = "Fuel consumed cannot be negative")
        Double fuelConsumed,

        @DecimalMin(value = "0.0", inclusive = true, message = "Revenue cannot be negative")
        BigDecimal revenue,

        @DecimalMin(value = "0.0", inclusive = true, message = "Fuel cost cannot be negative")
        BigDecimal fuelCost,

        @DecimalMin(value = "0.0", inclusive = true, message = "Toll cost cannot be negative")
        BigDecimal tollCost,

        @DecimalMin(value = "0.0", inclusive = true, message = "Driver allowance cannot be negative")
        BigDecimal driverAllowance,

        @DecimalMin(value = "0.0", inclusive = true, message = "Other cost cannot be negative")
        BigDecimal otherCost,

        String notes
) {}

