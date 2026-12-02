package org.example.backend.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.example.backend.config.JwtService;
import org.example.backend.entity.User;
import org.example.backend.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public record LoginRequest(
            @NotBlank(message = "Email is required") @Email(message = "Invalid email") String email,
            @NotBlank(message = "Password is required") String password
    ) {}

    @PostMapping("/login")
    public ResponseEntity<Object> login(@Valid @RequestBody LoginRequest request) {
        User user;
        try {
            user = userService.getUserByEmail(request.email().trim().toLowerCase());
        } catch (RuntimeException ex) {
            return unauthorized();
        }

        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            return unauthorized();
        }

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            return unauthorized();
        }

        String token = jwtService.generateToken(user);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", token);
        body.put("user", userSummary(user));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/me")
    public ResponseEntity<Object> me(@AuthenticationPrincipal User user) {
        if (user == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(userSummary(user));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().build();
    }

    private Map<String, Object> userSummary(User user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("userId", user.getUserId());
        map.put("name", user.getName());
        map.put("email", user.getEmail());
        map.put("role", user.getRole() != null ? user.getRole().getName() : null);
        return map;
    }

    private ResponseEntity<Object> unauthorized() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", 401);
        body.put("error", "Invalid email or password");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }
}
