package com.learnabilitypro.learnability.controller;

import com.learnabilitypro.learnability.service.DatabaseKeepAliveService;
import com.learnabilitypro.learnability.service.DatabaseKeepAliveService.KeepAliveSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class HealthControllerTest {

    @Mock
    private DatabaseKeepAliveService keepAliveService;

    @InjectMocks
    private HealthController healthController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(healthController).build();
    }

    @Test
    void healthReturnsOkWhenDatabaseIsUp() throws Exception {
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        when(keepAliveService.pingDatabase()).thenReturn(new KeepAliveSnapshot(
                "UP",
                12L,
                now,
                now,
                5L,
                0L,
                true,
                21_600_000L
        ));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database.status").value("UP"))
                .andExpect(jsonPath("$.database.latencyMs").value(12))
                .andExpect(jsonPath("$.database.keepAliveEnabled").value(true))
                .andExpect(jsonPath("$.database.keepAliveIntervalMs").value(21600000));
    }

    @Test
    void healthReturnsServiceUnavailableWhenDatabaseIsDown() throws Exception {
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        when(keepAliveService.pingDatabase()).thenReturn(new KeepAliveSnapshot(
                "DOWN",
                50L,
                now,
                null,
                1L,
                1L,
                true,
                21_600_000L
        ));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.database.status").value("DOWN"))
                .andExpect(jsonPath("$.database.consecutiveFailures").value(1));
    }
}
