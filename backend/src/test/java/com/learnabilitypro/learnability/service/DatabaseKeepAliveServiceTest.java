package com.learnabilitypro.learnability.service;

import com.learnabilitypro.learnability.config.SchedulingConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DatabaseKeepAliveServiceTest {

    private static final Instant FIXED_TIME = Instant.parse("2026-12-12T10:00:00Z");

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    void pingDatabaseUpdatesSnapshotOnSuccess() {
        DatabaseKeepAliveService service = new DatabaseKeepAliveService(
                jdbcTemplate,
                true,
                21_600_000L,
                "SELECT 1",
                Clock.fixed(FIXED_TIME, ZoneOffset.UTC)
        );

        DatabaseKeepAliveService.KeepAliveSnapshot snapshot = service.pingDatabase();

        verify(jdbcTemplate).execute("SELECT 1");
        assertEquals("UP", snapshot.status());
        assertNotNull(snapshot.latencyMs());
        assertTrue(snapshot.latencyMs() >= 0);
        assertEquals(FIXED_TIME, snapshot.lastPingAt());
        assertEquals(FIXED_TIME, snapshot.lastSuccessAt());
        assertEquals(1L, snapshot.totalPings());
        assertEquals(0L, snapshot.consecutiveFailures());
        assertTrue(snapshot.keepAliveEnabled());
        assertEquals(21_600_000L, snapshot.keepAliveIntervalMs());
    }

    @Test
    void pingDatabaseHandlesFailuresGracefullyAndResetsOnRecovery() {
        DatabaseKeepAliveService service = new DatabaseKeepAliveService(
                jdbcTemplate,
                true,
                21_600_000L,
                "SELECT 1",
                Clock.fixed(FIXED_TIME, ZoneOffset.UTC)
        );

        // First ping succeeds
        service.pingDatabase();

        // Second ping fails
        doThrow(new DataAccessResourceFailureException("Connection refused"))
                .when(jdbcTemplate).execute("SELECT 1");

        DatabaseKeepAliveService.KeepAliveSnapshot failedSnapshot = service.pingDatabase();
        assertEquals("DOWN", failedSnapshot.status());
        assertEquals(FIXED_TIME, failedSnapshot.lastSuccessAt());
        assertEquals(2L, failedSnapshot.totalPings());
        assertEquals(1L, failedSnapshot.consecutiveFailures());

        // Third ping recovers
        doNothing().when(jdbcTemplate).execute("SELECT 1");
        DatabaseKeepAliveService.KeepAliveSnapshot recoveredSnapshot = service.pingDatabase();
        assertEquals("UP", recoveredSnapshot.status());
        assertEquals(3L, recoveredSnapshot.totalPings());
        assertEquals(0L, recoveredSnapshot.consecutiveFailures());
    }

    @Test
    void scheduledKeepAliveRespectsEnabledFlag() {
        DatabaseKeepAliveService disabledService = new DatabaseKeepAliveService(
                jdbcTemplate,
                false,
                21_600_000L,
                "   ",
                Clock.fixed(FIXED_TIME, ZoneOffset.UTC)
        );

        disabledService.scheduledKeepAlive();
        verifyNoInteractions(jdbcTemplate);

        DatabaseKeepAliveService enabledService = new DatabaseKeepAliveService(
                jdbcTemplate,
                true,
                21_600_000L,
                "   ",
                Clock.fixed(FIXED_TIME, ZoneOffset.UTC)
        );

        enabledService.scheduledKeepAlive();
        verify(jdbcTemplate).execute("SELECT 1");
    }

    @Test
    void schedulingConfigIsConditionalOnProperty() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(SchedulingConfig.class);

        runner.withPropertyValues("application.db-keepalive.enabled=true")
                .run(context -> assertTrue(context.containsBean("schedulingConfig")));

        runner.withPropertyValues("application.db-keepalive.enabled=false")
                .run(context -> assertFalse(context.containsBean("schedulingConfig")));
    }
}
