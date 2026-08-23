package com.vsl.learning.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

// EARS[FR-008-16, FR-008-28..31, spec §5.2]: one row per practice attempt. `score` and
// `verdict` are validated/computed by PracticeService BEFORE this entity is constructed —
// this class stores whatever it is given, it does not re-validate.
@Entity
@Table(name = "practice_attempts")
public class PracticeAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "sign_id", nullable = false)
    private Long signId;

    @Column(nullable = false)
    private short score;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Verdict verdict;

    @Column(name = "predicted_label", nullable = false, length = 64)
    private String predictedLabel;

    @Column(nullable = false)
    private float confidence;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PracticeAttempt() {
    }

    public PracticeAttempt(Long userId, Long signId, int score, Verdict verdict,
                            String predictedLabel, float confidence, Instant createdAt) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.signId = Objects.requireNonNull(signId, "signId");
        this.score = (short) score;
        this.verdict = Objects.requireNonNull(verdict, "verdict");
        this.predictedLabel = Objects.requireNonNull(predictedLabel, "predictedLabel");
        this.confidence = confidence;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getSignId() {
        return signId;
    }

    public int getScore() {
        return score;
    }

    public Verdict getVerdict() {
        return verdict;
    }

    public String getPredictedLabel() {
        return predictedLabel;
    }

    public float getConfidence() {
        return confidence;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
