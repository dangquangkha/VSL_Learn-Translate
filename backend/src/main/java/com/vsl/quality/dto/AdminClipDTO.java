package com.vsl.quality.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.vsl.collection.entity.Clip;

import java.time.Instant;
import java.time.OffsetDateTime;

public record AdminClipDTO(
        Long id,
        Long signId,
        String sign,
        String participantCode,
        Integer frameCount,
        Clip.QualityStatus qualityStatus,
        JsonNode qualityMetrics,
        String rejectionReason,
        String reviewedBy,
        Instant reviewedAt,
        String videoUrl,
        Instant videoUrlExpiresAt,
        String landmarkUrl,
        Instant landmarkUrlExpiresAt,
        OffsetDateTime createdAt) {
}
