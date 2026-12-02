package org.example.backend.scoring.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.backend.common.exception.ScoringUnavailableException;
import org.example.backend.scoring.dto.ScoringRequest;
import org.example.backend.scoring.dto.ScoringResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Service
@RequiredArgsConstructor
@Slf4j
public class ScoringService implements IScoringService {

    private final RestClient restClient;

    @Override
    public ScoringResponse score(ScoringRequest request) {
        try {
            ScoringResponse response = restClient.post()
                    .uri("/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ScoringResponse.class);

            if (response == null) {
                throw new ScoringUnavailableException("Empty response from scoring service", null);
            }
            return response;

        } catch (RestClientResponseException e) { // 4xx or 5xx
            log.warn("Scoring service returned HTTP {}", e.getStatusCode().value());
            throw new ScoringUnavailableException("Scoring service error", e);
        } catch (RestClientException e) { // timeout, connection refused...
            log.warn("Scoring service unreachable: {}", e.getMessage());
            throw new ScoringUnavailableException("Scoring service unreachable", e);
        }
    }
}