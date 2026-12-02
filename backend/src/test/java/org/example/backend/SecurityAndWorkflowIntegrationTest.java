package org.example.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.backend.entity.Driver;
import org.example.backend.entity.Role;
import org.example.backend.entity.User;
import org.example.backend.entity.Vehicle;
import org.example.backend.enums.DriverStatus;
import org.example.backend.enums.RoleName;
import org.example.backend.enums.VehicleStatus;
import org.example.backend.repository.DriverRepository;
import org.example.backend.repository.RoleRepository;
import org.example.backend.repository.UserRepository;
import org.example.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndWorkflowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private String managerToken;
    private String driverToken;
    private Long vehicleId;
    private Long driverId;

    @BeforeEach
    void setupUsersAndFleet() throws Exception {
        Role managerRole = roleRepository.findByName(RoleName.FLEET_MANAGER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.FLEET_MANAGER).description("FM").build()));
        Role driverRole = roleRepository.findByName(RoleName.DRIVER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.DRIVER).description("Driver").build()));

        if (!userRepository.existsByEmail("fm.test@transitops.io")) {
            userRepository.save(User.builder()
                    .name("Test Manager").email("fm.test@transitops.io")
                    .password(passwordEncoder.encode("secret123")).enabled(true).role(managerRole).build());
        }
        if (!userRepository.existsByEmail("drv.test@transitops.io")) {
            userRepository.save(User.builder()
                    .name("Test Driver").email("drv.test@transitops.io")
                    .password(passwordEncoder.encode("secret123")).enabled(true).role(driverRole).build());
        }

        if (vehicleRepository.count() == 0) {
            Vehicle v = vehicleRepository.save(Vehicle.builder()
                    .registrationNumber("TN 99 INT 1001").vehicleName("Eicher Pro")
                    .vehicleModel("2024").vehicleType("LCV").maximumLoadCapacity(3500.0)
                    .currentOdometer(20000.0).acquisitionCost(new BigDecimal("1400000"))
                    .status(VehicleStatus.AVAILABLE).fuelType("DIESEL").expectedFuelEfficiencyKmPerL(12.0)
                    .serviceIntervalKm(10000.0).lastServiceOdometer(15000.0).build());
            vehicleId = v.getVehicleId();
        } else {
            vehicleId = vehicleRepository.findAll().get(0).getVehicleId();
        }

        if (driverRepository.count() == 0) {
            Driver d = driverRepository.save(Driver.builder()
                    .name("Karthik Demo").licenseNumber("TN99-2026-001").licenseCategory("LCV")
                    .licenseExpiryDate(LocalDate.now().plusYears(2)).contactNumber("9876543210")
                    .safetyScore(92).status(DriverStatus.AVAILABLE).build());
            driverId = d.getDriverId();
        } else {
            driverId = driverRepository.findAll().get(0).getDriverId();
        }

        managerToken = loginAndGetToken("fm.test@transitops.io", "secret123");
        driverToken = loginAndGetToken("drv.test@transitops.io", "secret123");
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void enforcesAuthenticationAndRoleBasedAuthorization() throws Exception {
        // Unauthenticated requests are rejected with 401
        mockMvc.perform(get("/api/vehicles")).andExpect(status().isUnauthorized());

        // Driver cannot access admin-only /api/users -> 403
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());

        // Driver cannot create vehicles -> 403
        mockMvc.perform(post("/api/vehicles")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // Fleet Manager cannot access admin-only /api/users -> 403
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isForbidden());

        // Invalid login returns 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"fm.test@transitops.io\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullPlacementDemoEndToEndWorkflow() throws Exception {
        // 1. Dashboard overview
        mockMvc.perform(get("/api/analytics/dashboard").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVehicles", greaterThanOrEqualTo(1)));

        // 2. Dispatch recommendation
        String recReq = """
                {
                  "source": "Coimbatore",
                  "destination": "Salem",
                  "cargoWeight": 1800,
                  "plannedDistance": 165,
                  "expectedRevenue": 14000,
                  "objective": "HIGHEST_PROFIT",
                  "fuelPricePerLiter": 100
                }
                """;
        mockMvc.perform(post("/api/dispatch/recommend")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleCombinationsCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.bestRecommendation.vehicleId").value(vehicleId));

        // 3. What-If simulator
        String simReq = String.format("""
                {
                  "scenarios": [
                    {"scenarioName": "Base", "vehicleId": %d, "plannedDistanceKm": 165, "cargoWeightKg": 1800, "fuelPricePerLiter": 100, "expectedRevenue": 14000},
                    {"scenarioName": "Fuel Hike", "vehicleId": %d, "plannedDistanceKm": 165, "cargoWeightKg": 1800, "fuelPricePerLiter": 115, "expectedRevenue": 14000}
                  ]
                }
                """, vehicleId, vehicleId);
        mockMvc.perform(post("/api/simulator/compare")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false))
                .andExpect(jsonPath("$.results", hasSize(2)));

        // 4. Create & dispatch trip
        String tripPayload = String.format("""
                {
                  "source": "Coimbatore",
                  "destination": "Salem",
                  "cargoWeight": 1800,
                  "plannedDistance": 165,
                  "revenue": 14000,
                  "status": "DISPATCHED",
                  "vehicle": {"vehicleId": %d},
                  "driver": {"driverId": %d}
                }
                """, vehicleId, driverId);
        MvcResult createRes = mockMvc.perform(post("/api/trips")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tripPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"))
                .andReturn();
        long tripId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("tripId").asLong();

        // 5. Complete trip
        String completePayload = """
                {
                  "actualDistance": 170,
                  "finalOdometer": 20170,
                  "fuelConsumed": 15,
                  "fuelCost": 1500,
                  "tollCost": 300,
                  "driverAllowance": 450,
                  "otherCost": 150
                }
                """;
        mockMvc.perform(post("/api/trips/" + tripId + "/complete")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // 6. Verify profitability & eco analytics
        mockMvc.perform(get("/api/analytics/trips/" + tripId + "/profitability")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usingEstimatedCost").value(false))
                .andExpect(jsonPath("$.actualRecordedCost").value(2400.0))
                .andExpect(jsonPath("$.profitOrLoss").value(11600.0));

        mockMvc.perform(get("/api/analytics/eco").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isEstimate").value(true));
    }
}

