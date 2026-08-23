package com.vsl.quality.worker;

import com.vsl.quality.service.QualityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Component
public final class QualityJobDispatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger(QualityJobDispatcher.class);

    private final QualityService service;
    private final QualityCheckWorker worker;
    private final Clock clock;
    private final QualityJobMetrics metrics;
    private final long staleAfterSeconds;
    private final int recoveryBatchSize;

    public QualityJobDispatcher(
            QualityService service,
            QualityCheckWorker worker,
            Clock clock,
            QualityJobMetrics metrics,
            @Value("${quality.recovery.stale-after-seconds:120}") long staleAfterSeconds,
            @Value("${quality.recovery.batch-size:100}") int recoveryBatchSize) {
        this.service = Objects.requireNonNull(service);
        this.worker = Objects.requireNonNull(worker);
        this.clock = Objects.requireNonNull(clock);
        this.metrics = Objects.requireNonNull(metrics);
        if (staleAfterSeconds < 1) {
            throw new IllegalArgumentException("staleAfterSeconds must be positive");
        }
        if (recoveryBatchSize < 1 || recoveryBatchSize > 500) {
            throw new IllegalArgumentException("recoveryBatchSize must be between 1 and 500");
        }
        this.staleAfterSeconds = staleAfterSeconds;
        this.recoveryBatchSize = recoveryBatchSize;
    }

    // EARS[FR-008, NFR-005]: In-memory submission is best effort; the DB row remains recoverable.
    public void dispatch(UUID jobId) {
        Objects.requireNonNull(jobId);
        try {
            CompletableFuture<Void> future = worker.process(jobId);
            if (future == null) {
                LOGGER.warn("Quality job submission returned no completion handle");
                return;
            }
            future.whenComplete((ignored, failure) -> {
                if (failure != null) {
                    metrics.recordExceptionalCompletion();
                    LOGGER.warn("Quality job execution ended exceptionally type={}",
                            failure.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException exception) {
            metrics.recordDispatchDeferred();
            LOGGER.warn("Quality job submission deferred to durable recovery type={}",
                    exception.getClass().getSimpleName());
        }
    }

    // EARS[NFR-005]: Recover startup/shutdown gaps and stale RUNNING jobs without duplicate claims.
    @Scheduled(
            initialDelayString = "${quality.recovery.initial-delay-ms:30000}",
            fixedDelayString = "${quality.recovery.delay-ms:30000}")
    public void recoverDurableJobs() {
        Instant staleBefore = clock.instant().minusSeconds(staleAfterSeconds);
        try {
            for (int recovered = 0;
                 recovered < recoveryBatchSize && service.recoverNextStale(staleBefore);
                 recovered++) {
                // Each call locks one stale row with SKIP LOCKED and returns it to PENDING.
            }
            for (UUID jobId : service.pendingJobIds(recoveryBatchSize)) {
                dispatch(jobId);
            }
            metrics.updatePendingBacklog(service.countPendingJobs());
        } catch (RuntimeException exception) {
            LOGGER.warn("Quality recovery scan deferred type={}", exception.getClass().getSimpleName());
        }
    }
}
