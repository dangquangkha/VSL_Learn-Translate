package com.vsl.quality.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.common.api.ApiException;
import com.vsl.quality.entity.ProcessingJob;
import com.vsl.quality.repository.ProcessingJobRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class QualityService {

    private static final Set<ProcessingJob.Status> NON_TERMINAL = Set.of(
            ProcessingJob.Status.PENDING, ProcessingJob.Status.RUNNING);

    private final ProcessingJobRepository jobs;
    private final ClipRepository clips;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public QualityService(
            ProcessingJobRepository jobs,
            ClipRepository clips,
            ObjectMapper objectMapper,
            Clock clock) {
        this.jobs = Objects.requireNonNull(jobs);
        this.clips = Objects.requireNonNull(clips);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.clock = Objects.requireNonNull(clock);
    }

    // EARS[FR-008]: Every completed clip gets at most one non-terminal quality job.
    @Transactional
    public UUID createJob(Long clipId) {
        return createJobIfAbsent(clipId).jobId();
    }

    @Transactional
    public JobCreation createJobIfAbsent(Long clipId) {
        requireClipForUpdate(clipId);
        Optional<ProcessingJob> existing = jobs.findFirstByClipIdAndStatusIn(clipId, NON_TERMINAL);
        if (existing.isPresent()) {
            return new JobCreation(existing.orElseThrow().getId(), false);
        }
        ProcessingJob created = ProcessingJob.pending(clipId, clock.instant());
        return new JobCreation(jobs.save(created).getId(), true);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<JobAttempt> claimPending(UUID jobId) {
        ProcessingJob job = requireJobForUpdate(jobId);
        if (!job.isPending() || job.hasExhaustedAttempts()) {
            return Optional.empty();
        }
        job.startAttempt(clock.instant());
        jobs.save(job);
        return Optional.of(toAttempt(job));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<JobAttempt> startRetryAttempt(UUID jobId, int expectedAttempt) {
        ProcessingJob job = requireJobForUpdate(jobId);
        if (!job.isCurrentAttempt(expectedAttempt) || job.hasExhaustedAttempts()) {
            return Optional.empty();
        }
        job.startAttempt(clock.instant());
        jobs.save(job);
        return Optional.of(toAttempt(job));
    }

    // EARS[NFR-005]: Return stale running work to the durable queue or terminalize it.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recoverNextStale(Instant staleBefore) {
        Objects.requireNonNull(staleBefore);
        Optional<ProcessingJob> candidate = jobs.findNextStaleRunningForUpdate(staleBefore);
        if (candidate.isEmpty()) {
            return false;
        }
        ProcessingJob job = candidate.orElseThrow();
        if (job.hasExhaustedAttempts()) {
            terminalize(job, "QUALITY_JOB_RECOVERY_EXHAUSTED", clock.instant(), true);
        } else {
            job.reschedule("QUALITY_JOB_STALE", clock.instant());
            jobs.save(job);
        }
        return true;
    }

    @Transactional(readOnly = true)
    public Clip loadClip(Long clipId) {
        return requireClip(clipId);
    }

    // EARS[FR-008]: Persist the complete metrics and decision atomically with job completion.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean completeAttempt(UUID jobId, int expectedAttempt, QualityEvaluation evaluation) {
        ProcessingJob job = requireJobForUpdate(jobId);
        if (!job.isCurrentAttempt(expectedAttempt)) {
            return false;
        }
        Clip clip = requireClip(job.getClipId());
        Instant now = clock.instant();
        ObjectNode metrics = Objects.requireNonNull(evaluation).metrics().deepCopy();
        metrics.put("evaluatedAt", now.toString());
        clip.applyAutomatedQuality(evaluation.decision(), metrics);
        job.complete(now);
        clips.save(clip);
        jobs.save(job);
        return true;
    }

    // EARS[NFR-005]: Exhausted transient failures remain observable and require review.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean failTerminal(UUID jobId, int expectedAttempt, String errorCode) {
        ProcessingJob job = requireJobForUpdate(jobId);
        if (!job.isCurrentAttempt(expectedAttempt)) {
            return false;
        }
        terminalize(job, errorCode, clock.instant(), false);
        return true;
    }

    @Transactional(readOnly = true)
    public java.util.List<UUID> pendingJobIds(int maximum) {
        int boundedMaximum = Math.max(1, Math.min(maximum, 500));
        return jobs.findPendingJobIds(org.springframework.data.domain.PageRequest.of(0, boundedMaximum));
    }

    @Transactional(readOnly = true)
    public long countPendingJobs() {
        return jobs.countByStatus(ProcessingJob.Status.PENDING);
    }

    private ProcessingJob requireJobForUpdate(UUID jobId) {
        if (jobId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "QUALITY_JOB_NOT_FOUND", "Quality job was not found");
        }
        return jobs.findByIdForUpdate(jobId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "QUALITY_JOB_NOT_FOUND", "Quality job was not found"));
    }

    private void terminalize(ProcessingJob job, String errorCode, Instant now, boolean exhaustedState) {
        Clip clip = requireClip(job.getClipId());
        if (exhaustedState) {
            job.failExhausted(errorCode, now);
        } else {
            job.fail(errorCode, now);
        }

        ObjectNode metrics = objectMapper.createObjectNode();
        metrics.put("detectorVersion", QualityEvaluator.DETECTOR_VERSION);
        metrics.put("decisionSource", "AUTOMATED");
        metrics.put("decision", Clip.QualityStatus.NEEDS_REVIEW.name());
        metrics.put("errorCode", errorCode);
        metrics.put("failedAt", now.toString());
        clip.applyAutomatedQuality(Clip.QualityStatus.NEEDS_REVIEW, metrics);

        clips.save(clip);
        jobs.save(job);
    }

    private Clip requireClip(Long clipId) {
        return clips.findById(clipId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "CLIP_NOT_FOUND", "Clip was not found"));
    }

    private Clip requireClipForUpdate(Long clipId) {
        if (clipId == null || clipId <= 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CLIP_NOT_FOUND", "Clip was not found");
        }
        return clips.findByIdForUpdate(clipId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "CLIP_NOT_FOUND", "Clip was not found"));
    }

    private static JobAttempt toAttempt(ProcessingJob job) {
        return new JobAttempt(job.getId(), job.getClipId(), job.getAttempts());
    }

    public record JobAttempt(UUID jobId, Long clipId, int attempt) {
    }

    public record JobCreation(UUID jobId, boolean created) {
    }

}
