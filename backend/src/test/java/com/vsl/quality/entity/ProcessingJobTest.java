package com.vsl.quality.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcessingJobTest {

    private static final Instant CREATED = Instant.parse("2026-08-23T00:00:00Z");

    @Test
    void recordsAttemptAndCompletesWithAuditTimestamp() {
        ProcessingJob job = ProcessingJob.pending(42L, CREATED);

        job.startAttempt(CREATED.plusSeconds(1));
        job.complete(CREATED.plusSeconds(2));

        assertThat(job.getId()).isNotNull();
        assertThat(job.getClipId()).isEqualTo(42L);
        assertThat(job.getAttempts()).isEqualTo(1);
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.COMPLETED);
        assertThat(job.getUpdatedAt()).isEqualTo(CREATED.plusSeconds(2));
        assertThat(job.getErrorCode()).isNull();
    }

    @Test
    void thirdFailedAttemptBecomesTerminalAndCannotRunAgain() {
        ProcessingJob job = ProcessingJob.pending(42L, CREATED);
        job.startAttempt(CREATED.plusSeconds(1));
        job.startAttempt(CREATED.plusSeconds(2));
        job.startAttempt(CREATED.plusSeconds(3));
        job.fail("CLIP_STORAGE_UNAVAILABLE", CREATED.plusSeconds(4));

        assertThat(job.getAttempts()).isEqualTo(3);
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.FAILED);
        assertThat(job.getErrorCode()).isEqualTo("CLIP_STORAGE_UNAVAILABLE");
        assertThatThrownBy(() -> job.startAttempt(CREATED.plusSeconds(5)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectedDispatchReturnsRunningJobToPendingWithoutLosingAttemptAudit() {
        ProcessingJob job = ProcessingJob.pending(42L, CREATED);
        job.startAttempt(CREATED.plusSeconds(1));

        job.reschedule("QUALITY_DISPATCH_UNAVAILABLE", CREATED.plusSeconds(2));

        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.PENDING);
        assertThat(job.getAttempts()).isEqualTo(1);
        assertThat(job.getErrorCode()).isEqualTo("QUALITY_DISPATCH_UNAVAILABLE");
        assertThat(job.getUpdatedAt()).isEqualTo(CREATED.plusSeconds(2));

        job.startAttempt(CREATED.plusSeconds(3));
        assertThat(job.getAttempts()).isEqualTo(2);
        assertThat(job.getErrorCode()).isNull();
    }
}
