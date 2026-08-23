package com.vsl.quality.dto;

import java.time.OffsetDateTime;

public record QualityClipFilter(
        String status,
        Long signId,
        String participantCode,
        OffsetDateTime from,
        OffsetDateTime to) {
}
