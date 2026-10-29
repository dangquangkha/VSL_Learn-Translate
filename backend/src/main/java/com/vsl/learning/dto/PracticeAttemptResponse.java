package com.vsl.learning.dto;

import com.vsl.learning.entity.Verdict;

import java.time.Instant;

// EARS[spec §5.4]: response 201 của POST /api/practice/attempts.
public record PracticeAttemptResponse(
        int score,
        Verdict verdict,
        int leitnerBox,
        Instant dueAt
) {
}
