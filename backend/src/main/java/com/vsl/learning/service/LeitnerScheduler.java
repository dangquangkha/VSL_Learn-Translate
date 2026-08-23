package com.vsl.learning.service;

import com.vsl.learning.entity.Verdict;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

// EARS[FR-008-14, FR-008-18..20, spec §5.5]: single source of truth for the Leitner
// verdict thresholds, box transition, and review-interval schedule. Both the score bands
// and the day offsets per box are declared exactly once here (NFR-008-05).
public final class LeitnerScheduler {

    private static final int MIN_BOX = 1;
    private static final int MAX_BOX = 5;

    // Bậc 1..5 -> số ngày giãn cách tới hạn ôn (spec §5.5).
    private static final int[] INTERVAL_DAYS_BY_BOX = {0, 0, 1, 3, 7, 14};

    private LeitnerScheduler() {
    }

    public static Verdict verdictFor(int score) {
        if (score >= 70) {
            return Verdict.PASS;
        }
        if (score >= 40) {
            return Verdict.NEAR;
        }
        return Verdict.FAIL;
    }

    public static int nextBox(int currentBox, Verdict verdict) {
        return switch (verdict) {
            case PASS -> Math.min(MAX_BOX, currentBox + 1);
            case NEAR -> currentBox;
            case FAIL -> MIN_BOX;
        };
    }

    public static Instant dueAt(Instant practicedAt, int box) {
        return practicedAt.plus(INTERVAL_DAYS_BY_BOX[box], ChronoUnit.DAYS);
    }
}
