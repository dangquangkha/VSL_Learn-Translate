package com.vsl.quality.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsl.collection.entity.Clip;
import com.vsl.quality.service.QualityEvaluation;
import com.vsl.quality.service.QualityInspectionEngine;
import com.vsl.quality.service.QualityService;
import com.vsl.quality.storage.QualityStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;
import java.util.Optional;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QualityCheckWorkerTest {

    @Mock
    private QualityService service;
    @Mock
    private QualityInspectionEngine engine;
    @Mock
    private QualityRetryBackoff backoff;
    @Mock
    private QualityJobMetrics metrics;

    private QualityCheckWorker worker;
    private UUID jobId;
    private Clip clip;

    @BeforeEach
    void setUp() {
        worker = new QualityCheckWorker(service, engine, backoff, metrics);
        jobId = UUID.randomUUID();
        clip = new Clip();
        org.mockito.Mockito.lenient().when(service.loadClip(101L)).thenReturn(clip);
    }

    @Test
    void retriesTransientStorageFailuresThenCompletesSuccessfulThirdAttempt() {
        when(service.claimPending(jobId))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 1)));
        when(service.startRetryAttempt(jobId, 1))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 2)));
        when(service.startRetryAttempt(jobId, 2))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 3)));
        QualityEvaluation accepted = new QualityEvaluation(
                Clip.QualityStatus.ACCEPTED, new ObjectMapper().createObjectNode());
        when(engine.inspect(clip))
                .thenThrow(new QualityStorageException("temporary"))
                .thenThrow(new QualityStorageException("temporary"))
                .thenReturn(accepted);

        worker.process(jobId).join();

        InOrder order = inOrder(backoff, service);
        order.verify(backoff).pause(1);
        order.verify(backoff).pause(2);
        verify(service).completeAttempt(jobId, 3, accepted);
        verify(service, never()).failTerminal(jobId, 3, "CLIP_STORAGE_UNAVAILABLE");
    }

    @Test
    void thirdTransientStorageFailureMarksTerminalFailure() {
        when(service.claimPending(jobId))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 1)));
        when(service.startRetryAttempt(jobId, 1))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 2)));
        when(service.startRetryAttempt(jobId, 2))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 3)));
        when(engine.inspect(clip)).thenThrow(new QualityStorageException("temporary"));

        worker.process(jobId).join();

        verify(backoff).pause(1);
        verify(backoff).pause(2);
        verify(service).failTerminal(jobId, 3, "CLIP_STORAGE_UNAVAILABLE");
        verify(service, never()).completeAttempt(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void needsReviewEvaluationCompletesWithoutRetry() {
        when(service.claimPending(jobId))
                .thenReturn(Optional.of(new QualityService.JobAttempt(jobId, 101L, 1)));
        QualityEvaluation review = new QualityEvaluation(
                Clip.QualityStatus.NEEDS_REVIEW, new ObjectMapper().createObjectNode());
        when(engine.inspect(clip)).thenReturn(review);

        worker.process(jobId).join();

        verify(service).completeAttempt(jobId, 1, review);
        verify(backoff, never()).pause(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void duplicateDispatchExitsWhenAnotherWorkerAlreadyClaimedJob() {
        when(service.claimPending(jobId)).thenReturn(Optional.empty());

        worker.process(jobId).join();

        verify(service, never()).loadClip(org.mockito.ArgumentMatchers.anyLong());
        verify(engine, never()).inspect(org.mockito.ArgumentMatchers.any());
    }
}
