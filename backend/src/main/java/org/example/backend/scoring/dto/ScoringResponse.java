package org.example.backend.scoring.dto;

public record ScoringResponse(
        double score,
        String modelVersion
) {}