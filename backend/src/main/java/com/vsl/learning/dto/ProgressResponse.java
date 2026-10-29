package com.vsl.learning.dto;

import java.util.List;

// EARS[FR-008-21, spec §5.4]: response của GET /api/practice/progress.
public record ProgressResponse(
        int streakDays,
        List<SignProgressDTO> perSign,
        List<RecentAttemptDTO> recentAttempts
) {
}
