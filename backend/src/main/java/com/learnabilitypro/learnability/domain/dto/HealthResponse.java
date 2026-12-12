package com.learnabilitypro.learnability.domain.dto;

import com.learnabilitypro.learnability.service.DatabaseKeepAliveService.KeepAliveSnapshot;

import java.time.Instant;

/**
 * Response payload for the backend and database health endpoint.
 */
public record HealthResponse(
        String status,
        KeepAliveSnapshot database,
        Instant timestamp
) {
}
