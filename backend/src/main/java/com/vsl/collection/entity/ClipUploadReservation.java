package com.vsl.collection.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

// EARS[FR-008, NFR-002]: Durable, participant-capability-scoped video/landmark upload pair.
@Entity
@Table(name = "clip_upload_reservations")
public class ClipUploadReservation {

    public enum Target { VIDEO, LANDMARK }

    @Id
    private UUID id;

    @Column(name = "participant_id", nullable = false)
    private Long participantId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "sign_id", nullable = false)
    private Long signId;

    @Column(name = "video_r2_key", unique = true, length = 512)
    private String videoR2Key;

    @Column(name = "landmark_r2_key", unique = true, length = 512)
    private String landmarkR2Key;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ClipUploadReservation() {
    }

    private ClipUploadReservation(
            UUID id,
            Long participantId,
            Long sessionId,
            Long signId,
            Instant createdAt,
            Instant expiresAt) {
        this.id = Objects.requireNonNull(id);
        this.participantId = requirePositive(participantId, "participantId");
        this.sessionId = requirePositive(sessionId, "sessionId");
        this.signId = requirePositive(signId, "signId");
        this.createdAt = Objects.requireNonNull(createdAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("expiresAt must be after createdAt");
        }
    }

    public static ClipUploadReservation pending(
            UUID id,
            Long participantId,
            Long sessionId,
            Long signId,
            Instant createdAt,
            Instant expiresAt) {
        return new ClipUploadReservation(
                id, participantId, sessionId, signId, createdAt, expiresAt);
    }

    public boolean matchesIntent(Long participantId, Long sessionId, Long signId, Instant now) {
        return consumedAt == null
                && this.participantId.equals(participantId)
                && this.sessionId.equals(sessionId)
                && this.signId.equals(signId)
                && Objects.requireNonNull(now).isBefore(expiresAt);
    }

    public void issue(Target target, String r2Key) {
        Objects.requireNonNull(target);
        String key = requireText(r2Key, "r2Key");
        if (consumedAt != null) {
            throw new IllegalStateException("Upload pair is already consumed");
        }
        if (target == Target.VIDEO) {
            if (videoR2Key != null) {
                throw new IllegalStateException("Video upload URL is already issued");
            }
            videoR2Key = key;
        } else {
            if (landmarkR2Key != null) {
                throw new IllegalStateException("Landmark upload URL is already issued");
            }
            landmarkR2Key = key;
        }
    }

    public boolean canConsume(
            String videoR2Key,
            String landmarkR2Key,
            Long participantId,
            Long sessionId,
            Long signId,
            Instant now) {
        return matchesIntent(participantId, sessionId, signId, now)
                && this.videoR2Key != null
                && this.landmarkR2Key != null
                && this.videoR2Key.equals(videoR2Key)
                && this.landmarkR2Key.equals(landmarkR2Key);
    }

    public void consume(Instant now) {
        Instant consumed = Objects.requireNonNull(now);
        if (consumedAt != null || videoR2Key == null || landmarkR2Key == null
                || !consumed.isBefore(expiresAt)) {
            throw new IllegalStateException("Upload pair cannot be consumed");
        }
        consumedAt = consumed;
    }

    private static Long requirePositive(Long value, String field) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(field + " must be positive");
        }
        return value;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    public UUID getId() { return id; }
    public Long getParticipantId() { return participantId; }
    public Long getSessionId() { return sessionId; }
    public Long getSignId() { return signId; }
    public String getVideoR2Key() { return videoR2Key; }
    public String getLandmarkR2Key() { return landmarkR2Key; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
