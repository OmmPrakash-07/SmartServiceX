package com.smartservice.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class ReportingClient {
    private final RestClient client;
    @Value("${reporting.service.url:http://localhost:8081}")
    private String reportingUrl;
    @Value("${internal.service.token:}")
    private String internalToken;

    public ReportingClient(RestClient.Builder builder) { this.client = builder.build(); }

    public Map<?, ?> getReport() {
        if (internalToken == null || internalToken.isBlank()) throw new IllegalStateException("INTERNAL_SERVICE_TOKEN must be configured");
        return client.get().uri(reportingUrl + "/reports.php")
                .header("X-Internal-Service-Token", internalToken)
                .retrieve().body(Map.class);
    }
}
