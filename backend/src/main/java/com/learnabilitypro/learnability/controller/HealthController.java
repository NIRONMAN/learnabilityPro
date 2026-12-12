package com.learnabilitypro.learnability.controller;

import com.learnabilitypro.learnability.domain.dto.HealthResponse;
import com.learnabilitypro.learnability.service.DatabaseKeepAliveService;
import com.learnabilitypro.learnability.service.DatabaseKeepAliveService.KeepAliveSnapshot;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Exposes an unauthenticated health endpoint that verifies and warms the database connection.
 */
@RestController
@RequestMapping("/api/health")
@Tag(name = "Health", description = "Service and database connectivity health check")
public class HealthController {

    private final DatabaseKeepAliveService keepAliveService;

    public HealthController(DatabaseKeepAliveService keepAliveService) {
        this.keepAliveService = keepAliveService;
    }

    @GetMapping
    @Operation(summary = "Check backend and database health")
    public ResponseEntity<HealthResponse> health() {
        KeepAliveSnapshot snapshot = keepAliveService.pingDatabase();
        boolean isUp = "UP".equals(snapshot.status());
        HealthResponse response = new HealthResponse(
                isUp ? "UP" : "DEGRADED",
                snapshot,
                Instant.now()
        );
        return isUp
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }
}
