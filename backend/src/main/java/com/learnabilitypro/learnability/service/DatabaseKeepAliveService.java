package com.learnabilitypro.learnability.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Periodically executes a lightweight SQL query to keep serverless PostgreSQL
 * databases (such as Supabase) warm and prevent automatic inactivity pauses.
 */
@Service
public class DatabaseKeepAliveService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseKeepAliveService.class);
    private static final String DEFAULT_QUERY = "SELECT 1";

    private final JdbcTemplate jdbcTemplate;
    private final boolean enabled;
    private final long intervalMs;
    private final String keepAliveQuery;
    private final Clock clock;
    private final AtomicReference<KeepAliveSnapshot> lastSnapshot;

    @Autowired
    public DatabaseKeepAliveService(
            JdbcTemplate jdbcTemplate,
            @Value("${application.db-keepalive.enabled:true}") boolean enabled,
            @Value("${application.db-keepalive.interval-ms:21600000}") long intervalMs,
            @Value("${application.db-keepalive.query:SELECT 1}") String keepAliveQuery) {
        this(jdbcTemplate, enabled, intervalMs, keepAliveQuery, Clock.systemUTC());
    }

    DatabaseKeepAliveService(
            JdbcTemplate jdbcTemplate,
            boolean enabled,
            long intervalMs,
            String keepAliveQuery,
            Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.enabled = enabled;
        this.intervalMs = intervalMs;
        this.keepAliveQuery = (keepAliveQuery == null || keepAliveQuery.isBlank())
                ? DEFAULT_QUERY
                : keepAliveQuery.trim();
        this.clock = clock;
        this.lastSnapshot = new AtomicReference<>(new KeepAliveSnapshot(
                "UNKNOWN",
                null,
                null,
                null,
                0L,
                0L,
                enabled,
                intervalMs
        ));
    }

    /**
     * Scheduled keep-alive task executed at the configured fixed delay.
     */
    @Scheduled(
            fixedDelayString = "${application.db-keepalive.interval-ms:21600000}",
            initialDelayString = "${application.db-keepalive.initial-delay-ms:60000}"
    )
    public void scheduledKeepAlive() {
        if (!enabled) {
            return;
        }
        KeepAliveSnapshot snapshot = pingDatabase();
        if ("UP".equals(snapshot.status())) {
            log.info("Scheduled database keep-alive ping succeeded in {} ms (total pings: {})",
                    snapshot.latencyMs(), snapshot.totalPings());
        }
    }

    /**
     * Executes a live lightweight database query and updates the keep-alive status snapshot.
     *
     * @return the updated database keep-alive snapshot
     */
    public KeepAliveSnapshot pingDatabase() {
        long startNanos = System.nanoTime();
        Instant pingAt = Instant.now(clock);
        try {
            jdbcTemplate.execute(keepAliveQuery);
            long latencyMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
            KeepAliveSnapshot updated = lastSnapshot.updateAndGet(prev -> new KeepAliveSnapshot(
                    "UP",
                    latencyMs,
                    pingAt,
                    pingAt,
                    prev.totalPings() + 1,
                    0L,
                    enabled,
                    intervalMs
            ));
            log.debug("Database ping succeeded in {} ms", latencyMs);
            return updated;
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
            KeepAliveSnapshot updated = lastSnapshot.updateAndGet(prev -> new KeepAliveSnapshot(
                    "DOWN",
                    latencyMs,
                    pingAt,
                    prev.lastSuccessAt(),
                    prev.totalPings() + 1,
                    prev.consecutiveFailures() + 1,
                    enabled,
                    intervalMs
            ));
            log.warn("Database keep-alive ping failed after {} ms (consecutive failures: {}): {}",
                    latencyMs, updated.consecutiveFailures(), ex.getMessage());
            return updated;
        }
    }

    /**
     * Returns the most recently recorded keep-alive snapshot without querying the database.
     */
    public KeepAliveSnapshot getLastSnapshot() {
        return lastSnapshot.get();
    }

    public record KeepAliveSnapshot(
            String status,
            Long latencyMs,
            Instant lastPingAt,
            Instant lastSuccessAt,
            long totalPings,
            long consecutiveFailures,
            boolean keepAliveEnabled,
            long keepAliveIntervalMs
    ) {
    }
}
