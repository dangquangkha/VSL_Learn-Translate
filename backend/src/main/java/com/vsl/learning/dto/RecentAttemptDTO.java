package com.vsl.learning.dto;

import com.vsl.learning.entity.Verdict;

import java.time.Instant;

// EARS[spec §5.4]: một phần tử của `recentAttempts` trong GET /api/practice/progress.
public record RecentAttemptDTO(
        String code,
        int score,
        Verdict verdict,
        Instant createdAt
) {
}
