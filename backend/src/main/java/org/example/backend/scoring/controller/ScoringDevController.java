package org.example.backend.scoring.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.scoring.dto.ScoringRequest;
import org.example.backend.scoring.dto.ScoringResponse;
import org.example.backend.scoring.service.IScoringService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// TEMPORARY: demo endpoint, to delete once the transaction flow uses IScoringService
@RestController
@RequestMapping("/api/dev/scoring")
@Profile("dev")
@RequiredArgsConstructor
public class ScoringDevController {
    private final IScoringService scoringService;

    @PostMapping
    public ScoringResponse score(@RequestBody ScoringRequest request) {
        return scoringService.score(request);
        }
    }
