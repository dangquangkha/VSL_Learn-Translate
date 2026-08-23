package com.vsl.quality.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.entity.Participant;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.collection.repository.ParticipantRepository;
import com.vsl.common.api.ApiException;
import com.vsl.quality.dto.AdminClipDTO;
import com.vsl.quality.dto.QualityClipFilter;
import com.vsl.quality.storage.ClipArtifactStorage;
import com.vsl.quality.storage.QualityStorageException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

@Service
public class AdminQualityService {

    private static final Duration PRESIGNED_VALIDITY = Duration.ofMinutes(15);

    private final ClipRepository clips;
    private final ParticipantRepository participants;
    private final ClipArtifactStorage storage;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AdminQualityService(
            ClipRepository clips,
            ParticipantRepository participants,
            ClipArtifactStorage storage,
            ObjectMapper objectMapper,
            Clock clock) {
        this.clips = Objects.requireNonNull(clips);
        this.participants = Objects.requireNonNull(participants);
        this.storage = Objects.requireNonNull(storage);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.clock = Objects.requireNonNull(clock);
    }

    // EARS[FR-010]: Filter before pagination and expose private artifacts only through expiring URLs.
    @Transactional(readOnly = true)
    public Page<AdminClipDTO> list(QualityClipFilter filter, Pageable pageable) {
        QualityClipFilter safeFilter = filter == null
                ? new QualityClipFilter("NEEDS_REVIEW", null, null, null, null)
                : filter;
        Clip.QualityStatus status = parseStatus(safeFilter.status(), "INVALID_QUALITY_FILTER");
        Long participantId = resolveParticipantFilter(safeFilter.participantCode());
        if (participantId != null && participantId < 0) {
            return Page.empty(pageable);
        }

        Specification<Clip> specification = (root, query, cb) -> cb.equal(root.get("qualityStatus"), status);
        if (safeFilter.signId() != null) {
            specification = specification.and((root, query, cb) ->
                    cb.equal(root.get("signId"), safeFilter.signId()));
        }
        if (participantId != null) {
            specification = specification.and((root, query, cb) ->
                    cb.equal(root.get("participantId"), participantId));
        }
        if (safeFilter.from() != null) {
            specification = specification.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get("createdAt"), safeFilter.from()));
        }
        if (safeFilter.to() != null) {
            specification = specification.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.get("createdAt"), safeFilter.to()));
        }
        return clips.findAll(specification, pageable).map(this::toDto);
    }

    // EARS[FR-011, FR-027]: Apply an atomic, audited ADMIN decision.
    @Transactional
    public AdminClipDTO review(
            Long clipId,
            String decisionText,
            String rejectionReason,
            String reviewerId) {
        Clip clip = clips.findByIdForUpdate(clipId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "CLIP_NOT_FOUND", "Clip was not found"));
        if (clip.getQualityStatus() != Clip.QualityStatus.NEEDS_REVIEW) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_QUALITY_TRANSITION",
                    "Clip is not awaiting review");
        }
        Clip.QualityStatus decision = parseReviewDecision(decisionText);
        if (decision == Clip.QualityStatus.REJECTED
                && (rejectionReason == null || rejectionReason.isBlank())) {
            throw invalidReview("A rejection reason is required");
        }
        if (decision == Clip.QualityStatus.REJECTED && rejectionReason.length() > 512) {
            throw invalidReview("Rejection reason must not exceed 512 characters");
        }
        if (reviewerId == null || reviewerId.isBlank()) {
            throw invalidReview("Reviewer identity is required");
        }

        Instant now = clock.instant();
        ObjectNode metrics = copyMetrics(clip.getQualityMetrics());
        metrics.put("decisionSource", "ADMIN");
        metrics.put("decision", decision.name());
        metrics.put("reviewerId", reviewerId);
        metrics.put("reviewedAt", now.toString());
        if (decision == Clip.QualityStatus.REJECTED) {
            metrics.put("rejectionReason", rejectionReason.trim());
        } else {
            metrics.putNull("rejectionReason");
        }
        clip.applyAdminReview(decision, rejectionReason, reviewerId, now, metrics);
        clips.save(clip);
        return toDto(clip);
    }

    private AdminClipDTO toDto(Clip clip) {
        Participant participant = participants.findById(clip.getParticipantId())
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "QUALITY_DATA_UNAVAILABLE", "Participant metadata is unavailable"));
        ClipArtifactStorage.PresignedDownload video = presign(clip.getR2VideoKey());
        ClipArtifactStorage.PresignedDownload landmark = presign(clip.getR2LandmarkKey());
        return new AdminClipDTO(
                clip.getId(),
                clip.getSignId(),
                clip.getLabel(),
                participant.getParticipantCode(),
                clip.getFrameCount(),
                clip.getQualityStatus(),
                clip.getQualityMetrics() == null ? null : clip.getQualityMetrics().deepCopy(),
                clip.getRejectionReason(),
                clip.getReviewedBy(),
                clip.getReviewedAt(),
                video == null ? null : video.url(),
                video == null ? null : video.expiresAt(),
                landmark == null ? null : landmark.url(),
                landmark == null ? null : landmark.expiresAt(),
                clip.getCreatedAt());
    }

    private ClipArtifactStorage.PresignedDownload presign(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return storage.presignGet(key, PRESIGNED_VALIDITY);
        } catch (QualityStorageException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CLIP_STORAGE_UNAVAILABLE",
                    "Clip storage is unavailable");
        }
    }

    private Long resolveParticipantFilter(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return participants.findByParticipantCode(code.trim())
                .map(Participant::getId)
                .orElse(-1L);
    }

    private ObjectNode copyMetrics(JsonNode metrics) {
        return metrics != null && metrics.isObject()
                ? (ObjectNode) metrics.deepCopy()
                : objectMapper.createObjectNode();
    }

    private static Clip.QualityStatus parseReviewDecision(String value) {
        Clip.QualityStatus status = parseStatus(value, "INVALID_REVIEW_DECISION");
        if (status != Clip.QualityStatus.ACCEPTED && status != Clip.QualityStatus.REJECTED) {
            throw invalidReview("Decision must be ACCEPTED or REJECTED");
        }
        return status;
    }

    private static Clip.QualityStatus parseStatus(String value, String code) {
        try {
            String normalized = value == null || value.isBlank() ? "NEEDS_REVIEW" : value;
            return Clip.QualityStatus.valueOf(normalized.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, code, "Quality status is invalid");
        }
    }

    private static ApiException invalidReview(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_DECISION", message);
    }
}
