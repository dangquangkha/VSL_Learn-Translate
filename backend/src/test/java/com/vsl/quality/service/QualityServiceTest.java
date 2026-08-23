package com.vsl.quality.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.quality.entity.ProcessingJob;
import com.vsl.quality.repository.ProcessingJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QualityServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-23T00:00:00Z");

    @Mock
    private ProcessingJobRepository jobs;
    @Mock
    private ClipRepository clips;

    private QualityService service;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper();
        service = new QualityService(jobs, clips, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createJobIsIdempotentWhileClipHasNonTerminalJob() {
        ProcessingJob existing = ProcessingJob.pending(101L, NOW);
        when(clips.findByIdForUpdate(101L)).thenReturn(Optional.of(clip()));
        when(jobs.findFirstByClipIdAndStatusIn(101L,
                Set.of(ProcessingJob.Status.PENDING, ProcessingJob.Status.RUNNING)))
                .thenReturn(Optional.of(existing));

        UUID id = service.createJob(101L);

        assertThat(id).isEqualTo(existing.getId());
        verify(clips).findByIdForUpdate(101L);
    }

    @Test
    void claimsPendingJobExactlyOnce() {
        ProcessingJob job = ProcessingJob.pending(101L, NOW);
        when(jobs.findByIdForUpdate(job.getId())).thenReturn(Optional.of(job));

        Optional<QualityService.JobAttempt> first = service.claimPending(job.getId());
        Optional<QualityService.JobAttempt> duplicate = service.claimPending(job.getId());

        assertThat(first).hasValueSatisfying(attempt -> {
            assertThat(attempt.attempt()).isEqualTo(1);
            assertThat(attempt.clipId()).isEqualTo(101L);
        });
        assertThat(duplicate).isEmpty();
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.RUNNING);
    }

    @Test
    void retriesOnlyTheCurrentlyClaimedAttempt() {
        ProcessingJob job = ProcessingJob.pending(101L, NOW);
        job.startAttempt(NOW);
        when(jobs.findByIdForUpdate(job.getId())).thenReturn(Optional.of(job));

        Optional<QualityService.JobAttempt> stale = service.startRetryAttempt(job.getId(), 0);
        Optional<QualityService.JobAttempt> next = service.startRetryAttempt(job.getId(), 1);

        assertThat(stale).isEmpty();
        assertThat(next).hasValueSatisfying(attempt -> assertThat(attempt.attempt()).isEqualTo(2));
    }

    @Test
    void staleRunningJobReturnsToPendingForDurableRecovery() {
        ProcessingJob job = ProcessingJob.pending(101L, NOW);
        job.startAttempt(NOW);
        when(jobs.findNextStaleRunningForUpdate(NOW.minusSeconds(120)))
                .thenReturn(Optional.of(job));

        boolean found = service.recoverNextStale(NOW.minusSeconds(120));

        assertThat(found).isTrue();
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.PENDING);
        assertThat(job.getAttempts()).isEqualTo(1);
        assertThat(job.getErrorCode()).isEqualTo("QUALITY_JOB_STALE");
    }

    @Test
    void completeAttemptPersistsAutomatedDecisionAndCompletesJob() {
        ProcessingJob job = ProcessingJob.pending(101L, NOW);
        job.startAttempt(NOW);
        Clip clip = clip();
        when(jobs.findByIdForUpdate(job.getId())).thenReturn(Optional.of(job));
        when(clips.findById(101L)).thenReturn(Optional.of(clip));
        ObjectNode metrics = mapper.createObjectNode().put("detectorVersion", "quality-v1");

        boolean completed = service.completeAttempt(job.getId(), 1,
                new QualityEvaluation(Clip.QualityStatus.ACCEPTED, metrics));

        assertThat(completed).isTrue();
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.COMPLETED);
        assertThat(clip.getQualityStatus()).isEqualTo(Clip.QualityStatus.ACCEPTED);
        assertThat(clip.getQualityMetrics().path("detectorVersion").asText()).isEqualTo("quality-v1");
        assertThat(clip.getQualityMetrics().path("evaluatedAt").asText()).isEqualTo(NOW.toString());
        verify(jobs).save(job);
        verify(clips).save(clip);
    }

    @Test
    void terminalFailureMarksJobFailedAndClipNeedsReview() {
        ProcessingJob job = ProcessingJob.pending(101L, NOW);
        job.startAttempt(NOW);
        job.startAttempt(NOW);
        job.startAttempt(NOW);
        Clip clip = clip();
        when(jobs.findByIdForUpdate(job.getId())).thenReturn(Optional.of(job));
        when(clips.findById(101L)).thenReturn(Optional.of(clip));

        boolean failed = service.failTerminal(job.getId(), 3, "CLIP_STORAGE_UNAVAILABLE");

        assertThat(failed).isTrue();
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.FAILED);
        assertThat(job.getErrorCode()).isEqualTo("CLIP_STORAGE_UNAVAILABLE");
        assertThat(clip.getQualityStatus()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(clip.getQualityMetrics().path("errorCode").asText())
                .isEqualTo("CLIP_STORAGE_UNAVAILABLE");
        assertThat(clip.getQualityMetrics().path("decisionSource").asText()).isEqualTo("AUTOMATED");
    }

    @Test
    void staleWorkerCannotOverwriteNewerAttempt() {
        ProcessingJob job = ProcessingJob.pending(101L, NOW);
        job.startAttempt(NOW);
        job.startAttempt(NOW);
        Clip clip = clip();
        when(jobs.findByIdForUpdate(job.getId())).thenReturn(Optional.of(job));

        boolean completed = service.completeAttempt(job.getId(), 1,
                new QualityEvaluation(Clip.QualityStatus.ACCEPTED, mapper.createObjectNode()));

        assertThat(completed).isFalse();
        assertThat(job.getStatus()).isEqualTo(ProcessingJob.Status.RUNNING);
        assertThat(clip.getQualityStatus()).isEqualTo(Clip.QualityStatus.PENDING);
    }

    private static Clip clip() {
        Clip clip = new Clip();
        ReflectionTestUtils.setField(clip, "id", 101L);
        clip.setParticipantId(5L);
        clip.setSignId(7L);
        clip.setLabel("xin_chao");
        return clip;
    }
}
