package org.example.backend.scoring.service;

import org.example.backend.scoring.dto.ScoringRequest;
import org.example.backend.scoring.dto.ScoringResponse;

public interface IScoringService {
    ScoringResponse score(ScoringRequest request);
}
