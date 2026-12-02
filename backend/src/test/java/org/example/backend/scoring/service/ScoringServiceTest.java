package org.example.backend.scoring.service;

import org.example.backend.common.exception.ScoringUnavailableException;
import org.example.backend.scoring.dto.ScoringRequest;
import org.example.backend.scoring.dto.ScoringResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.math.BigDecimal;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ScoringServiceTest {

    private MockRestServiceServer server;
    private ScoringService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ml-test");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new ScoringService(builder.build());
    }

    private ScoringRequest request() {
        return new ScoringRequest("TRANSFER", new BigDecimal("181.000"),
                new BigDecimal("181.000"), BigDecimal.ZERO);
    }

    @Test
    void returnsScoreWhenServiceResponds() {
        server.expect(requestTo("http://ml-test/predict"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"score\":0.97,\"modelVersion\":\"v2\"}", MediaType.APPLICATION_JSON));

        ScoringResponse response = service.score(request());

        assertThat(response.score()).isEqualTo(0.97);
        assertThat(response.modelVersion()).isEqualTo("v2");
    }

    @Test
    void throwsUnavailableOnServerError() {
        server.expect(requestTo("http://ml-test/predict")).andRespond(withServerError());

        assertThatThrownBy(() -> service.score(request()))
                .isInstanceOf(ScoringUnavailableException.class);
    }

    @Test
    void throwsUnavailableOnNetworkFailure() {
        server.expect(requestTo("http://ml-test/predict"))
                .andRespond(req -> { throw new IOException("timeout"); });

        assertThatThrownBy(() -> service.score(request()))
                .isInstanceOf(ScoringUnavailableException.class);
    }
}