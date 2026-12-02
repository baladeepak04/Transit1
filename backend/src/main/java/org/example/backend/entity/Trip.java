package org.example.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;
import org.example.backend.enums.TripStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "trips",
        indexes = {
                @Index(name = "idx_trips_status", columnList = "status"),
                @Index(name = "idx_trips_vehicle", columnList = "vehicle_id"),
                @Index(name = "idx_trips_driver", columnList = "driver_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long tripId;

    @NotBlank(message = "Source is required")
    @Column(nullable = false, length = 100)
    private String source;

    @NotBlank(message = "Destination is required")
    @Column(nullable = false, length = 100)
    private String destination;

    @NotNull(message = "Cargo weight is required")
    @Positive(message = "Cargo weight must be greater than zero")
    @Column(nullable = false)
    private Double cargoWeight;

    @NotNull(message = "Planned distance is required")
    @Positive(message = "Distance must be greater than zero")
    @Column(nullable = false)
    private Double plannedDistance;

    private Double actualDistance;

    private Double fuelConsumed;

    @DecimalMin(value = "0.0", inclusive = true)
    @Column(precision = 12, scale = 2)
    private BigDecimal revenue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private TripStatus status = TripStatus.DRAFT;

    private LocalDateTime plannedDepartureDate;

    private LocalDateTime dispatchTime;

    private LocalDateTime completionTime;

    private Double finalOdometer;

    @Column(length = 40)
    private String optimizationObjective;

    private Double recommendationScore;

    private Double estimatedFuelLiters;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedFuelCost;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedTollCost;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedDriverAllowance;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedOtherCost;

    @Column(precision = 12, scale = 2)
    private BigDecimal estimatedTotalCost;

    private Double estimatedCo2Kg;

    private Double sourceLat;

    private Double sourceLng;

    private Double destLat;

    private Double destLng;

    private Double routeDistanceKm;

    private Double routeDurationMinutes;

    @Column(length = 500)
    private String notes;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "vehicle_id", nullable = false)
    @JsonIgnoreProperties({"trips", "maintenanceLogs", "fuelLogs", "expenses", "hibernateLazyInitializer", "handler"})
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "driver_id", nullable = false)
    @JsonIgnoreProperties({"trips", "hibernateLazyInitializer", "handler"})
    private Driver driver;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
