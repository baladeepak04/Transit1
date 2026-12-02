package org.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backend.dto.DispatchRecommendationRequest;
import org.example.backend.dto.DispatchRecommendationResponse;
import org.example.backend.service.DispatchOptimizerService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dispatch")
@RequiredArgsConstructor
public class DispatchController {

    private final DispatchOptimizerService dispatchOptimizerService;

    @PostMapping("/recommend")
    public DispatchRecommendationResponse recommend(@Valid @RequestBody DispatchRecommendationRequest request) {
        return dispatchOptimizerService.recommend(request);
    }
}

