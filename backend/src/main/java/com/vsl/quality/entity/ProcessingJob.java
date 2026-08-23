package com.vsl.quality.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

// EARS[FR-008, NFR-005]: Durable lifecycle for one asynchronous clip quality check.
@Entity
@Table(name = "processing_jobs")
public class ProcessingJob {

    public enum Type { QUALITY_CHECK }

    public enum Status { PENDING, RUNNING, COMPLETED, FAILED }

    private static final int MAX_ATTEMPTS = 3;
    private static final Pattern SAFE_ERROR_CODE = Pattern.compile("[A-Z0-9_]{1,64}");

    @Id
    private UUID id;

    @Column(name = "clip_id", nullable = false)
    private Long clipId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Type type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Status status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProcessingJob() {
    }

    private ProcessingJob(Long clipId, Instant now) {
        this.id = UUID.randomUUID();
        this.clipId = Objects.requireNonNull(clipId);
        this.type = Type.QUALITY_CHECK;
        this.status = Status.PENDING;
        this.attempts = 0;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public static ProcessingJob pending(Long clipId, Instant now) {
        if (clipId == null || clipId <= 0) {
            throw new IllegalArgumentException("clipId must be positive");
        }
        return new ProcessingJob(clipId, now);
    }

    public void startAttempt(Instant now) {
        requireNotTerminal();
        if (attempts >= MAX_ATTEMPTS) {
            throw new IllegalStateException("Quality job has exhausted its attempts");
        }
        attempts++;
        status = Status.RUNNING;
        errorCode = null;
        updatedAt = Objects.requireNonNull(now);
    }

    public void complete(Instant now) {
        if (status != Status.RUNNING) {
            throw new IllegalStateException("Only a running quality job can complete");
        }
        status = Status.COMPLETED;
        errorCode = null;
        updatedAt = Objects.requireNonNull(now);
    }

    public void reschedule(String code, Instant now) {
        if (status != Status.RUNNING || attempts < 1 || attempts >= MAX_ATTEMPTS) {
            throw new IllegalStateException("Only a retryable running quality job can be rescheduled");
        }
        requireSafeErrorCode(code);
        status = Status.PENDING;
        errorCode = code;
        updatedAt = Objects.requireNonNull(now);
    }

    public void fail(String code, Instant now) {
        if (status != Status.RUNNING || attempts < 1) {
            throw new IllegalStateException("Only a running quality job can fail");
        }
        requireSafeErrorCode(code);
        status = Status.FAILED;
        errorCode = code;
        updatedAt = Objects.requireNonNull(now);
    }

    public void failExhausted(String code, Instant now) {
        if (status == Status.COMPLETED || status == Status.FAILED || attempts < MAX_ATTEMPTS) {
            throw new IllegalStateException("Only an exhausted non-terminal quality job can fail");
        }
        requireSafeErrorCode(code);
        status = Status.FAILED;
        errorCode = code;
        updatedAt = Objects.requireNonNull(now);
    }

    private void requireNotTerminal() {
        if (status == Status.COMPLETED || status == Status.FAILED) {
            throw new IllegalStateException("Terminal quality jobs cannot run again");
        }
    }

    private static void requireSafeErrorCode(String code) {
        if (code == null || !SAFE_ERROR_CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("errorCode must be a stable sanitized code");
        }
    }

    @PrePersist
    void initialize() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = createdAt;
        }
    }

    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public Long getClipId() { return clipId; }
    public Type getType() { return type; }
    public Status getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public String getErrorCode() { return errorCode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public boolean isPending() { return status == Status.PENDING; }
    public boolean isRunning() { return status == Status.RUNNING; }
    public boolean hasExhaustedAttempts() { return attempts >= MAX_ATTEMPTS; }
    public boolean isCurrentAttempt(int expectedAttempt) {
        return status == Status.RUNNING && attempts == expectedAttempt;
    }
}
