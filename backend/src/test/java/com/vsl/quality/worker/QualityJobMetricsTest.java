package com.vsl.quality.worker;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class QualityJobMetricsTest {

    @Test
    void recordsLatencyRetryFailureDispatchAndBacklogWithoutPayloadTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        QualityJobMetrics metrics = new QualityJobMetrics(registry);

        metrics.recordExecution(Duration.ofMillis(25), "ACCEPTED");
        metrics.recordRetry("CLIP_STORAGE_UNAVAILABLE");
        metrics.recordTerminalFailure("CLIP_STORAGE_UNAVAILABLE");
        metrics.recordDispatchDeferred();
        metrics.recordExceptionalCompletion();
        metrics.updatePendingBacklog(7);

        assertThat(registry.get("vsl.quality.job.duration")
                .tag("outcome", "ACCEPTED").timer().count()).isEqualTo(1);
        assertThat(registry.get("vsl.quality.job.events")
                .tag("event", "retry").tag("code", "CLIP_STORAGE_UNAVAILABLE")
                .counter().count()).isEqualTo(1);
        assertThat(registry.get("vsl.quality.job.events")
                .tag("event", "terminal_failure").tag("code", "CLIP_STORAGE_UNAVAILABLE")
                .counter().count()).isEqualTo(1);
        assertThat(registry.get("vsl.quality.job.events")
                .tag("event", "dispatch_deferred").tag("code", "NONE")
                .counter().count()).isEqualTo(1);
        assertThat(registry.get("vsl.quality.job.events")
                .tag("event", "exceptional_completion").tag("code", "NONE")
                .counter().count()).isEqualTo(1);
        assertThat(registry.get("vsl.quality.jobs.pending").gauge().value()).isEqualTo(7);
    }
}
