package org.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backend.dto.SimulatorDtos.SimulationComparisonResponse;
import org.example.backend.dto.SimulatorDtos.SimulationRequest;
import org.example.backend.service.TripSimulatorService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/simulator")
@RequiredArgsConstructor
public class SimulatorController {

    private final TripSimulatorService tripSimulatorService;

    @PostMapping("/compare")
    public SimulationComparisonResponse compare(@Valid @RequestBody SimulationRequest request) {
        return tripSimulatorService.simulate(request);
    }
}

