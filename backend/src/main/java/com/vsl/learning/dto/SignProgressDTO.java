package com.vsl.learning.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

// EARS[spec §5.4]: một phần tử của `perSign` trong GET /api/practice/progress.
public record SignProgressDTO(
        String code,
        int leitnerBox,
        Instant dueAt,
        int lastScore,
        int totalAttempts,
        int passedAttempts,
        @JsonProperty("isDue") boolean isDue
) {
}
