package com.vsl.collection.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;

// EARS[FR-C04]: Clip entity — metadata for each recorded clip (video/landmark pair)
@Entity
@Table(name = "clips")
public class Clip {

    public enum QualityStatus { PENDING, ACCEPTED, REJECTED, NEEDS_REVIEW }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id")
    private Long sessionId;

    @Column(name = "participant_id", nullable = false)
    private Long participantId;

    @Column(name = "sign_id")
    private Long signId;

    @Column(nullable = false, length = 64)
    private String label;

    @Column(name = "r2_video_key", length = 512)
    private String r2VideoKey;

    @Column(name = "r2_landmark_key", length = 512)
    private String r2LandmarkKey;

    @Column(name = "duration_seconds")
    private Double durationSeconds;

    @Column(name = "frame_count")
    private Integer frameCount;

    private Double fps;

    @Enumerated(EnumType.STRING)
    @Column(name = "quality_status", nullable = false, length = 32)
    private QualityStatus qualityStatus = QualityStatus.PENDING;

    @Column(name = "quality_score")
    private Double qualityScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "quality_metrics", columnDefinition = "jsonb")
    private JsonNode qualityMetrics;

    @Column(name = "rejection_reason", length = 512)
    private String rejectionReason;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public Clip() {}

    @PrePersist
    protected void onCreate() {
        createdAt = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Long getParticipantId() { return participantId; }
    public void setParticipantId(Long participantId) { this.participantId = participantId; }
    public Long getSignId() { return signId; }
    public void setSignId(Long signId) { this.signId = signId; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getR2VideoKey() { return r2VideoKey; }
    public void setR2VideoKey(String r2VideoKey) { this.r2VideoKey = r2VideoKey; }
    public String getR2LandmarkKey() { return r2LandmarkKey; }
    public void setR2LandmarkKey(String r2LandmarkKey) { this.r2LandmarkKey = r2LandmarkKey; }
    public Double getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Double durationSeconds) { this.durationSeconds = durationSeconds; }
    public Integer getFrameCount() { return frameCount; }
    public void setFrameCount(Integer frameCount) { this.frameCount = frameCount; }
    public Double getFps() { return fps; }
    public void setFps(Double fps) { this.fps = fps; }
    public QualityStatus getQualityStatus() { return qualityStatus; }
    public void setQualityStatus(QualityStatus qualityStatus) { this.qualityStatus = qualityStatus; }
    public Double getQualityScore() { return qualityScore; }
    public void setQualityScore(Double qualityScore) { this.qualityScore = qualityScore; }
    public JsonNode getQualityMetrics() { return qualityMetrics; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public String getReviewedBy() { return reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    // EARS[FR-008]: Automated checks may only accept a clip or send it to review.
    public void applyAutomatedQuality(QualityStatus decision, JsonNode metrics) {
        if (decision != QualityStatus.ACCEPTED && decision != QualityStatus.NEEDS_REVIEW) {
            throw new IllegalArgumentException("Automated quality decision must be ACCEPTED or NEEDS_REVIEW");
        }
        qualityStatus = decision;
        qualityMetrics = Objects.requireNonNull(metrics).deepCopy();
        rejectionReason = null;
        reviewedBy = null;
        reviewedAt = null;
    }

    // EARS[FR-011, FR-027]: ADMIN review is an audited transition from NEEDS_REVIEW only.
    public void applyAdminReview(
            QualityStatus decision,
            String reason,
            String reviewer,
            Instant reviewedAt,
            JsonNode metrics) {
        if (qualityStatus != QualityStatus.NEEDS_REVIEW) {
            throw new IllegalStateException("Clip is not awaiting review");
        }
        if (decision != QualityStatus.ACCEPTED && decision != QualityStatus.REJECTED) {
            throw new IllegalArgumentException("ADMIN decision must be ACCEPTED or REJECTED");
        }
        if (decision == QualityStatus.REJECTED && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("Rejected clips require a reason");
        }
        if (reviewer == null || reviewer.isBlank()) {
            throw new IllegalArgumentException("Reviewer identity is required");
        }
        qualityStatus = decision;
        rejectionReason = decision == QualityStatus.REJECTED ? reason.trim() : null;
        reviewedBy = reviewer;
        this.reviewedAt = Objects.requireNonNull(reviewedAt);
        qualityMetrics = Objects.requireNonNull(metrics).deepCopy();
    }
}
