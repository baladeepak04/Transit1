package org.example.backend.config;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.*;
import org.example.backend.enums.*;
import org.example.backend.repository.*;
import org.example.backend.service.RoleService;
import org.example.backend.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final RoleService roleService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;
    private final FuelLogRepository fuelLogRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final ExpenseRepository expenseRepository;
    private final AuditLogRepository auditLogRepository;

    @Value("${transitops.seed.demo-data:true}")
    private boolean seedDemoData;

    @Value("${transitops.seed.admin-password:TransitOps#2026}")
    private String defaultAdminPassword;

    private static final Map<RoleName, String> ROLE_DESCRIPTIONS = Map.of(
            RoleName.ADMIN, "Full system access",
            RoleName.FLEET_MANAGER, "Manages vehicles, drivers, and trips",
            RoleName.DRIVER, "Driver-level access",
            RoleName.SAFETY_OFFICER, "Oversees safety and compliance",
            RoleName.FINANCIAL_ANALYST, "Views and manages expenses/costs"
    );

    @Override
    @Transactional
    public void run(String... args) {
        for (RoleName roleName : RoleName.values()) {
            if (!roleService.existsByName(roleName)) {
                Role role = Role.builder()
                        .name(roleName)
                        .description(ROLE_DESCRIPTIONS.get(roleName))
                        .createdAt(LocalDateTime.now())
                        .build();
                roleService.saveRole(role);
            }
        }

        seedUserIfMissing("Admin", "admin@transitops.io", RoleName.ADMIN);

        if (!seedDemoData) {
            return;
        }

        seedUserIfMissing("Arjun Mehta (Fleet Manager)", "manager@transitops.io", RoleName.FLEET_MANAGER);
        seedUserIfMissing("Priya Nair (Safety Officer)", "safety@transitops.io", RoleName.SAFETY_OFFICER);
        seedUserIfMissing("Rohan Kulkarni (Analyst)", "finance@transitops.io", RoleName.FINANCIAL_ANALYST);
        seedUserIfMissing("Karthik Raja (Driver)", "driver@transitops.io", RoleName.DRIVER);

        if (vehicleRepository.count() == 0 && driverRepository.count() == 0) {
            seedFleetOperations();
        }

        driverRepository.findByLicenseNumber("TN38-2021-009412").ifPresent(d -> {
            if (d.getAccountEmail() == null || d.getAccountEmail().isBlank()) {
                d.setAccountEmail("driver@transitops.io");
                driverRepository.save(d);
            }
        });

        if (auditLogRepository.count() == 0) {
            auditLogRepository.saveAll(List.of(
                    AuditLog.builder()
                            .action("TRIP_DISPATCHED")
                            .entityType("TRIP")
                            .entityId(4L)
                            .summary("Dispatched Coimbatore -> Hyderabad on TN 66 EF 2209 with Prakash Raj")
                            .actorEmail("manager@transitops.io")
                            .actorRole("FLEET_MANAGER")
                            .createdAt(LocalDateTime.now().minusHours(7))
                            .build(),
                    AuditLog.builder()
                            .action("MAINTENANCE_OPENED")
                            .entityType("MAINTENANCE")
                            .entityId(1L)
                            .summary("KL 07 XY 1184 · Engine Overhaul (Turbocharger pressure drop)")
                            .actorEmail("safety@transitops.io")
                            .actorRole("SAFETY_OFFICER")
                            .createdAt(LocalDateTime.now().minusDays(2))
                            .build(),
                    AuditLog.builder()
                            .action("TRIP_COMPLETED")
                            .entityType("TRIP")
                            .entityId(1L)
                            .summary("Completed Coimbatore -> Chennai · 512.0 km logged on KA 01 MN 7731")
                            .actorEmail("driver@transitops.io")
                            .actorRole("DRIVER")
                            .createdAt(LocalDateTime.now().minusDays(13))
                            .build()
            ));
        }
    }

    private void seedUserIfMissing(String name, String email, RoleName roleName) {
        if (!userService.existsByEmail(email)) {
            Role role = roleService.getRoleByName(roleName);
            User user = User.builder()
                    .name(name)
                    .email(email)
                    .password(passwordEncoder.encode(defaultAdminPassword))
                    .enabled(true)
                    .role(role)
                    .build();
            userService.saveUser(user);
            return;
        }
        User existing = userService.getUserByEmail(email);
        if (existing != null && passwordEncoder.matches("admin123", existing.getPassword())) {
            existing.setPassword(passwordEncoder.encode(defaultAdminPassword));
            userRepository.save(existing);
        }
    }

    private void seedFleetOperations() {
        Vehicle v1 = vehicleRepository.save(Vehicle.builder()
                .registrationNumber("TN 09 AB 4471")
                .vehicleName("Tata Ace Gold")
                .vehicleModel("2024 BS6")
                .vehicleType("LCV")
                .maximumLoadCapacity(1500.0)
                .currentOdometer(24500.0)
                .acquisitionCost(new BigDecimal("680000.00"))
                .status(VehicleStatus.AVAILABLE)
                .region("Coimbatore")
                .fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(15.2)
                .serviceIntervalKm(10000.0)
                .lastServiceOdometer(19500.0)
                .lastServiceDate(LocalDate.now().minusDays(45))
                .build());

        Vehicle v2 = vehicleRepository.save(Vehicle.builder()
                .registrationNumber("TN 38 CX 9012")
                .vehicleName("Eicher Pro 2049")
                .vehicleModel("2023 HD")
                .vehicleType("LCV")
                .maximumLoadCapacity(3200.0)
                .currentOdometer(48900.0)
                .acquisitionCost(new BigDecimal("1450000.00"))
                .status(VehicleStatus.AVAILABLE)
                .region("Coimbatore")
                .fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(11.4)
                .serviceIntervalKm(10000.0)
                .lastServiceOdometer(40000.0)
                .lastServiceDate(LocalDate.now().minusDays(80))
                .build());

        Vehicle v3 = vehicleRepository.save(Vehicle.builder()
                .registrationNumber("KA 01 MN 7731")
                .vehicleName("Ashok Leyland Dost+")
                .vehicleModel("2024 CNG")
                .vehicleType("LCV")
                .maximumLoadCapacity(2500.0)
                .currentOdometer(18200.0)
                .acquisitionCost(new BigDecimal("920000.00"))
                .status(VehicleStatus.AVAILABLE)
                .region("Bengaluru")
                .fuelType("CNG")
                .expectedFuelEfficiencyKmPerL(14.8)
                .serviceIntervalKm(10000.0)
                .lastServiceOdometer(15000.0)
                .lastServiceDate(LocalDate.now().minusDays(25))
                .build());

        Vehicle v4 = vehicleRepository.save(Vehicle.builder()
                .registrationNumber("TN 01 DK 5508")
                .vehicleName("BharatBenz 1617R")
                .vehicleModel("2022 Sleeper")
                .vehicleType("HGV")
                .maximumLoadCapacity(10500.0)
                .currentOdometer(92400.0)
                .acquisitionCost(new BigDecimal("2850000.00"))
                .status(VehicleStatus.AVAILABLE)
                .region("Chennai")
                .fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(5.4)
                .serviceIntervalKm(15000.0)
                .lastServiceOdometer(76000.0)
                .lastServiceDate(LocalDate.now().minusDays(110))
                .build());

        Vehicle v5 = vehicleRepository.save(Vehicle.builder()
                .registrationNumber("TN 66 EF 2209")
                .vehicleName("Tata Prima 2825")
                .vehicleModel("2023 LongHaul")
                .vehicleType("HGV")
                .maximumLoadCapacity(14000.0)
                .currentOdometer(61300.0)
                .acquisitionCost(new BigDecimal("3400000.00"))
                .status(VehicleStatus.ON_TRIP)
                .region("Coimbatore")
                .fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(4.8)
                .serviceIntervalKm(15000.0)
                .lastServiceOdometer(52000.0)
                .lastServiceDate(LocalDate.now().minusDays(60))
                .build());

        Vehicle v6 = vehicleRepository.save(Vehicle.builder()
                .registrationNumber("KL 07 XY 1184")
                .vehicleName("Mahindra Furio 7")
                .vehicleModel("2022 MCV")
                .vehicleType("MCV")
                .maximumLoadCapacity(4500.0)
                .currentOdometer(73100.0)
                .acquisitionCost(new BigDecimal("1790000.00"))
                .status(VehicleStatus.IN_SHOP)
                .region("Kochi")
                .fuelType("DIESEL")
                .expectedFuelEfficiencyKmPerL(8.2)
                .serviceIntervalKm(10000.0)
                .lastServiceOdometer(62000.0)
                .lastServiceDate(LocalDate.now().minusDays(120))
                .build());

        Driver d1 = driverRepository.save(Driver.builder()
                .name("Karthik Raja")
                .licenseNumber("TN38-2021-009412")
                .licenseCategory("HGV")
                .licenseExpiryDate(LocalDate.now().plusMonths(18))
                .contactNumber("9876543210")
                .safetyScore(94)
                .status(DriverStatus.AVAILABLE)
                .allowedVehicleTypes("LCV,MCV,HGV")
                .maxDailyDistanceKm(750.0)
                .build());

        Driver d2 = driverRepository.save(Driver.builder()
                .name("Suresh Babu")
                .licenseNumber("TN09-2019-045123")
                .licenseCategory("LCV")
                .licenseExpiryDate(LocalDate.now().plusMonths(9))
                .contactNumber("9845012345")
                .safetyScore(88)
                .status(DriverStatus.AVAILABLE)
                .allowedVehicleTypes("LCV,MCV")
                .maxDailyDistanceKm(500.0)
                .build());

        Driver d3 = driverRepository.save(Driver.builder()
                .name("Murugan S")
                .licenseNumber("KA01-2020-077421")
                .licenseCategory("HGV")
                .licenseExpiryDate(LocalDate.now().plusDays(12))
                .contactNumber("9790112233")
                .safetyScore(82)
                .status(DriverStatus.AVAILABLE)
                .allowedVehicleTypes("LCV,MCV,HGV")
                .maxDailyDistanceKm(650.0)
                .build());

        Driver d4 = driverRepository.save(Driver.builder()
                .name("Vignesh Kumar")
                .licenseNumber("TN66-2018-011890")
                .licenseCategory("LCV")
                .licenseExpiryDate(LocalDate.now().minusDays(15))
                .contactNumber("9940223344")
                .safetyScore(76)
                .status(DriverStatus.AVAILABLE)
                .allowedVehicleTypes("LCV")
                .restrictions("Renewal pending")
                .build());

        Driver d5 = driverRepository.save(Driver.builder()
                .name("Prakash Raj")
                .licenseNumber("TN01-2022-034561")
                .licenseCategory("HGV")
                .licenseExpiryDate(LocalDate.now().plusYears(2))
                .contactNumber("9600334455")
                .safetyScore(91)
                .status(DriverStatus.ON_TRIP)
                .allowedVehicleTypes("LCV,MCV,HGV")
                .maxDailyDistanceKm(800.0)
                .build());

        // Fuel logs (to drive real observed fuel efficiency & trends)
        fuelLogRepository.saveAll(List.of(
                FuelLog.builder().vehicle(v1).fuelDate(LocalDate.now().minusDays(22)).liters(25.0).cost(new BigDecimal("2450.00")).odometerReading(23900.0).fuelConsumed(375.0).remarks("Coimbatore depot fill").build(),
                FuelLog.builder().vehicle(v1).fuelDate(LocalDate.now().minusDays(10)).liters(40.0).cost(new BigDecimal("3960.00")).odometerReading(24500.0).fuelConsumed(600.0).remarks("Highway refill").build(),
                FuelLog.builder().vehicle(v2).fuelDate(LocalDate.now().minusDays(20)).liters(55.0).cost(new BigDecimal("5445.00")).odometerReading(48100.0).fuelConsumed(610.0).remarks("Salem highway").build(),
                FuelLog.builder().vehicle(v2).fuelDate(LocalDate.now().minusDays(6)).liters(72.0).cost(new BigDecimal("7200.00")).odometerReading(48900.0).fuelConsumed(800.0).remarks("Full tank").build(),
                FuelLog.builder().vehicle(v3).fuelDate(LocalDate.now().minusDays(15)).liters(30.0).cost(new BigDecimal("2550.00")).odometerReading(17750.0).fuelConsumed(445.0).remarks("CNG station").build(),
                FuelLog.builder().vehicle(v3).fuelDate(LocalDate.now().minusDays(3)).liters(30.0).cost(new BigDecimal("2580.00")).odometerReading(18200.0).fuelConsumed(450.0).remarks("CNG station").build(),
                FuelLog.builder().vehicle(v4).fuelDate(LocalDate.now().minusDays(18)).liters(120.0).cost(new BigDecimal("12000.00")).odometerReading(91600.0).fuelConsumed(630.0).remarks("Chennai corridor").build(),
                FuelLog.builder().vehicle(v4).fuelDate(LocalDate.now().minusDays(5)).liters(155.0).cost(new BigDecimal("15655.00")).odometerReading(92400.0).fuelConsumed(800.0).remarks("Return haul").build()
        ));

        // Maintenance logs
        maintenanceLogRepository.saveAll(List.of(
                MaintenanceLog.builder().vehicle(v6).maintenanceType("Engine Overhaul").issue("Turbocharger pressure drop").description("Scheduled turbo & injector cleaning").cost(new BigDecimal("24500.00")).startDate(LocalDate.now().minusDays(2)).odometerAtService(73100.0).status(MaintenanceStatus.ACTIVE).build(),
                MaintenanceLog.builder().vehicle(v4).maintenanceType("Brake Inspection").issue("Rear pad wear").description("Replaced rear brake pads").cost(new BigDecimal("8200.00")).startDate(LocalDate.now().minusDays(40)).endDate(LocalDate.now().minusDays(39)).odometerAtService(76000.0).status(MaintenanceStatus.COMPLETED).build(),
                MaintenanceLog.builder().vehicle(v2).maintenanceType("Oil & Filter").issue("10,000 km periodic service").description("Synthetic oil change").cost(new BigDecimal("5400.00")).startDate(LocalDate.now().minusDays(80)).endDate(LocalDate.now().minusDays(80)).odometerAtService(40000.0).status(MaintenanceStatus.COMPLETED).build()
        ));

        // Completed & active trips with linked expenses & fuel logs
        Trip t1 = tripRepository.save(Trip.builder()
                .source("Coimbatore").destination("Chennai")
                .cargoWeight(2400.0).plannedDistance(505.0).actualDistance(512.0)
                .fuelConsumed(45.5).revenue(new BigDecimal("28500.00"))
                .status(TripStatus.COMPLETED)
                .plannedDepartureDate(LocalDateTime.now().minusDays(14))
                .dispatchTime(LocalDateTime.now().minusDays(14))
                .completionTime(LocalDateTime.now().minusDays(13))
                .finalOdometer(48900.0)
                .optimizationObjective("HIGHEST_PROFIT").recommendationScore(86.4)
                .estimatedFuelLiters(45.0).estimatedFuelCost(new BigDecimal("4500.00"))
                .estimatedTollCost(new BigDecimal("883.75")).estimatedDriverAllowance(new BigDecimal("1262.50"))
                .estimatedOtherCost(new BigDecimal("350.00")).estimatedTotalCost(new BigDecimal("6996.25"))
                .estimatedCo2Kg(120.6)
                .sourceLat(11.0168).sourceLng(76.9558).destLat(13.0827).destLng(80.2707)
                .routeDistanceKm(505.0).routeDurationMinutes(495.0)
                .vehicle(v2).driver(d1)
                .build());

        Trip t2 = tripRepository.save(Trip.builder()
                .source("Bengaluru").destination("Coimbatore")
                .cargoWeight(1950.0).plannedDistance(365.0).actualDistance(368.0)
                .fuelConsumed(24.8).revenue(new BigDecimal("21200.00"))
                .status(TripStatus.COMPLETED)
                .plannedDepartureDate(LocalDateTime.now().minusDays(9))
                .dispatchTime(LocalDateTime.now().minusDays(9))
                .completionTime(LocalDateTime.now().minusDays(8))
                .finalOdometer(18200.0)
                .optimizationObjective("BEST_FUEL_EFFICIENCY").recommendationScore(91.2)
                .estimatedFuelLiters(24.5).estimatedFuelCost(new BigDecimal("2107.00"))
                .estimatedTollCost(new BigDecimal("638.75")).estimatedDriverAllowance(new BigDecimal("912.50"))
                .estimatedOtherCost(new BigDecimal("350.00")).estimatedTotalCost(new BigDecimal("4008.25"))
                .estimatedCo2Kg(48.02)
                .sourceLat(12.9716).sourceLng(77.5946).destLat(11.0168).destLng(76.9558)
                .routeDistanceKm(365.0).routeDurationMinutes(390.0)
                .vehicle(v3).driver(d2)
                .build());

        Trip t3 = tripRepository.save(Trip.builder()
                .source("Chennai").destination("Madurai")
                .cargoWeight(8200.0).plannedDistance(462.0).actualDistance(470.0)
                .fuelConsumed(92.0).revenue(new BigDecimal("14800.00"))
                .status(TripStatus.COMPLETED)
                .plannedDepartureDate(LocalDateTime.now().minusDays(5))
                .dispatchTime(LocalDateTime.now().minusDays(5))
                .completionTime(LocalDateTime.now().minusDays(4))
                .finalOdometer(92400.0)
                .optimizationObjective("BALANCED").recommendationScore(68.5)
                .estimatedFuelLiters(88.0).estimatedFuelCost(new BigDecimal("8800.00"))
                .estimatedTollCost(new BigDecimal("808.50")).estimatedDriverAllowance(new BigDecimal("1155.00"))
                .estimatedOtherCost(new BigDecimal("350.00")).estimatedTotalCost(new BigDecimal("11113.50"))
                .estimatedCo2Kg(235.84)
                .sourceLat(13.0827).sourceLng(80.2707).destLat(9.9252).destLng(78.1198)
                .routeDistanceKm(462.0).routeDurationMinutes(440.0)
                .vehicle(v4).driver(d3)
                .build());

        Trip t4 = tripRepository.save(Trip.builder()
                .source("Coimbatore").destination("Hyderabad")
                .cargoWeight(11200.0).plannedDistance(915.0).actualDistance(380.0)
                .revenue(new BigDecimal("54000.00"))
                .status(TripStatus.DISPATCHED)
                .plannedDepartureDate(LocalDateTime.now().minusHours(8))
                .dispatchTime(LocalDateTime.now().minusHours(7))
                .optimizationObjective("HIGHEST_PROFIT").recommendationScore(84.0)
                .estimatedFuelLiters(190.6).estimatedFuelCost(new BigDecimal("19060.00"))
                .estimatedTollCost(new BigDecimal("1601.25")).estimatedDriverAllowance(new BigDecimal("2287.50"))
                .estimatedOtherCost(new BigDecimal("350.00")).estimatedTotalCost(new BigDecimal("23298.75"))
                .estimatedCo2Kg(510.8)
                .sourceLat(11.0168).sourceLng(76.9558).destLat(17.3850).destLng(78.4867)
                .routeDistanceKm(915.0).routeDurationMinutes(940.0)
                .vehicle(v5).driver(d5)
                .build());

        // Linked trip fuel logs & expenses for accurate actual trip profitability
        fuelLogRepository.saveAll(List.of(
                FuelLog.builder().vehicle(v2).trip(t1).fuelDate(LocalDate.now().minusDays(13)).liters(45.5).cost(new BigDecimal("4550.00")).odometerReading(48900.0).fuelConsumed(512.0).remarks("Trip #1 fuel").build(),
                FuelLog.builder().vehicle(v3).trip(t2).fuelDate(LocalDate.now().minusDays(8)).liters(24.8).cost(new BigDecimal("2130.00")).odometerReading(18200.0).fuelConsumed(368.0).remarks("Trip #2 CNG").build(),
                FuelLog.builder().vehicle(v4).trip(t3).fuelDate(LocalDate.now().minusDays(4)).liters(92.0).cost(new BigDecimal("9290.00")).odometerReading(92400.0).fuelConsumed(470.0).remarks("Trip #3 diesel").build()
        ));

        expenseRepository.saveAll(List.of(
                Expense.builder().vehicle(v2).trip(t1).expenseType(ExpenseType.TOLL).amount(new BigDecimal("920.00")).expenseDate(LocalDate.now().minusDays(13)).description("NH44 + Chennai bypass toll").build(),
                Expense.builder().vehicle(v2).trip(t1).expenseType(ExpenseType.DRIVER_ALLOWANCE).amount(new BigDecimal("1300.00")).expenseDate(LocalDate.now().minusDays(13)).description("Driver batta").build(),
                Expense.builder().vehicle(v3).trip(t2).expenseType(ExpenseType.TOLL).amount(new BigDecimal("610.00")).expenseDate(LocalDate.now().minusDays(8)).description("Hosur - Salem toll").build(),
                Expense.builder().vehicle(v3).trip(t2).expenseType(ExpenseType.DRIVER_ALLOWANCE).amount(new BigDecimal("950.00")).expenseDate(LocalDate.now().minusDays(8)).description("Driver allowance").build(),
                Expense.builder().vehicle(v4).trip(t3).expenseType(ExpenseType.TOLL).amount(new BigDecimal("1450.00")).expenseDate(LocalDate.now().minusDays(4)).description("Heavy axle toll").build(),
                Expense.builder().vehicle(v4).trip(t3).expenseType(ExpenseType.DRIVER_ALLOWANCE).amount(new BigDecimal("2200.00")).expenseDate(LocalDate.now().minusDays(4)).description("Driver allowance").build(),
                Expense.builder().vehicle(v4).trip(t3).expenseType(ExpenseType.LOADING_UNLOADING).amount(new BigDecimal("2400.00")).expenseDate(LocalDate.now().minusDays(4)).description("Dock labor + detention").build(),
                Expense.builder().vehicle(v1).expenseType(ExpenseType.INSURANCE).amount(new BigDecimal("14500.00")).expenseDate(LocalDate.now().minusDays(18)).description("Annual commercial policy").build(),
                Expense.builder().vehicle(v5).expenseType(ExpenseType.PERMIT).amount(new BigDecimal("4200.00")).expenseDate(LocalDate.now().minusDays(11)).description("Interstate national permit").build()
        ));
    }
}
