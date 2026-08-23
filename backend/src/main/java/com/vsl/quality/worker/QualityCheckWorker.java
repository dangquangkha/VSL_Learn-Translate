package com.vsl.quality.worker;

import com.vsl.collection.entity.Clip;
import com.vsl.quality.service.QualityEvaluation;
import com.vsl.quality.service.QualityInspectionEngine;
import com.vsl.quality.service.QualityService;
import com.vsl.quality.storage.QualityStorageException;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.time.Duration;

@Component
public class QualityCheckWorker {

    private static final int MAX_ATTEMPTS = 3;

    private final QualityService service;
    private final QualityInspectionEngine engine;
    private final QualityRetryBackoff backoff;
    private final QualityJobMetrics metrics;

    public QualityCheckWorker(
            QualityService service,
            QualityInspectionEngine engine,
            QualityRetryBackoff backoff,
            QualityJobMetrics metrics) {
        this.service = Objects.requireNonNull(service);
        this.engine = Objects.requireNonNull(engine);
        this.backoff = Objects.requireNonNull(backoff);
        this.metrics = Objects.requireNonNull(metrics);
    }

    // EARS[FR-008, NFR-005]: Run quality asynchronously and retry only transient dependencies.
    @Async("qualityExecutor")
    public CompletableFuture<Void> process(UUID jobId) {
        Objects.requireNonNull(jobId);
        long startedNanos = System.nanoTime();
        String outcome = "EXCEPTION";
        try {
            Optional<QualityService.JobAttempt> claimed = service.claimPending(jobId);
            if (claimed.isEmpty()) {
                outcome = "NOT_CLAIMED";
                return CompletableFuture.completedFuture(null);
            }
            QualityService.JobAttempt attempt = claimed.orElseThrow();
            while (true) {
                try {
                    Clip clip = service.loadClip(attempt.clipId());
                    QualityEvaluation evaluation = engine.inspect(clip);
                    boolean completed = service.completeAttempt(jobId, attempt.attempt(), evaluation);
                    outcome = completed ? evaluation.decision().name() : "STALE_ATTEMPT";
                    return CompletableFuture.completedFuture(null);
                } catch (QualityStorageException exception) {
                    String errorCode = "CLIP_STORAGE_UNAVAILABLE";
                    metrics.recordRetry(errorCode);
                    Optional<QualityService.JobAttempt> retry = retryOrFail(attempt, errorCode);
                    if (retry.isEmpty()) {
                        outcome = "FAILED_OR_STALE";
                        return CompletableFuture.completedFuture(null);
                    }
                    attempt = retry.orElseThrow();
                } catch (DataAccessException exception) {
                    String errorCode = "QUALITY_DEPENDENCY_UNAVAILABLE";
                    metrics.recordRetry(errorCode);
                    Optional<QualityService.JobAttempt> retry = retryOrFail(attempt, errorCode);
                    if (retry.isEmpty()) {
                        outcome = "FAILED_OR_STALE";
                        return CompletableFuture.completedFuture(null);
                    }
                    attempt = retry.orElseThrow();
                } catch (RuntimeException exception) {
                    if (service.failTerminal(jobId, attempt.attempt(), "QUALITY_JOB_FAILED")) {
                        metrics.recordTerminalFailure("QUALITY_JOB_FAILED");
                    }
                    outcome = "FAILED_OR_STALE";
                    return CompletableFuture.completedFuture(null);
                }
            }
        } finally {
            metrics.recordExecution(
                    Duration.ofNanos(Math.max(0L, System.nanoTime() - startedNanos)), outcome);
        }
    }

    private Optional<QualityService.JobAttempt> retryOrFail(
            QualityService.JobAttempt attempt, String errorCode) {
        if (attempt.attempt() >= MAX_ATTEMPTS) {
            if (service.failTerminal(attempt.jobId(), attempt.attempt(), errorCode)) {
                metrics.recordTerminalFailure(errorCode);
            }
            return Optional.empty();
        }
        try {
            backoff.pause(attempt.attempt());
            return service.startRetryAttempt(attempt.jobId(), attempt.attempt());
        } catch (QualityRetryInterruptedException exception) {
            if (service.failTerminal(
                    attempt.jobId(), attempt.attempt(), "QUALITY_JOB_INTERRUPTED")) {
                metrics.recordTerminalFailure("QUALITY_JOB_INTERRUPTED");
            }
            return Optional.empty();
        }
    }
}
