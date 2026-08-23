package com.vsl.quality.worker;

import com.vsl.quality.service.QualityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QualityJobDispatcherTest {

    private static final Instant NOW = Instant.parse("2026-08-23T00:10:00Z");

    @Mock
    private QualityService service;
    @Mock
    private QualityCheckWorker worker;
    @Mock
    private QualityJobMetrics metrics;

    private QualityJobDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        dispatcher = new QualityJobDispatcher(
                service, worker, Clock.fixed(NOW, ZoneOffset.UTC), metrics, 120, 100);
    }

    @Test
    void executorRejectionDoesNotEscapeAfterCommitAndJobRemainsDurable() {
        UUID jobId = UUID.randomUUID();
        when(worker.process(jobId)).thenThrow(new TaskRejectedException("queue full"));

        assertThatCode(() -> dispatcher.dispatch(jobId)).doesNotThrowAnyException();
    }

    @Test
    void recoveryReschedulesStaleRowsThenDispatchesPersistedPendingJobs() {
        Instant staleBefore = NOW.minusSeconds(120);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(service.recoverNextStale(staleBefore)).thenReturn(true, false);
        when(service.pendingJobIds(100)).thenReturn(List.of(first, second));
        when(service.countPendingJobs()).thenReturn(2L);
        when(worker.process(first)).thenReturn(CompletableFuture.completedFuture(null));
        when(worker.process(second)).thenReturn(CompletableFuture.completedFuture(null));

        dispatcher.recoverDurableJobs();

        verify(service, times(2)).recoverNextStale(staleBefore);
        verify(worker).process(first);
        verify(worker).process(second);
    }
}
