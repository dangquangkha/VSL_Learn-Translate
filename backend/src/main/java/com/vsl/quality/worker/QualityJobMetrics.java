package com.vsl.quality.worker;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

@Component
public final class QualityJobMetrics {

    private static final Pattern SAFE_CODE = Pattern.compile("[A-Z0-9_]{1,64}");

    private final MeterRegistry registry;
    private final AtomicLong pendingBacklog = new AtomicLong();

    public QualityJobMetrics(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry);
        Gauge.builder("vsl.quality.jobs.pending", pendingBacklog, AtomicLong::doubleValue)
                .description("Persisted quality jobs waiting to be claimed")
                .register(registry);
    }

    // EARS[NFR-006]: Low-cardinality operational metrics never include object keys or payload data.
    public void recordExecution(Duration duration, String outcome) {
        String safeOutcome = safeTag(outcome);
        Timer.builder("vsl.quality.job.duration")
                .tag("outcome", safeOutcome)
                .register(registry)
                .record(Objects.requireNonNull(duration));
    }

    public void recordRetry(String errorCode) {
        event("retry", errorCode);
    }

    public void recordTerminalFailure(String errorCode) {
        event("terminal_failure", errorCode);
    }

    public void recordDispatchDeferred() {
        event("dispatch_deferred", "NONE");
    }

    public void recordExceptionalCompletion() {
        event("exceptional_completion", "NONE");
    }

    public void updatePendingBacklog(long pending) {
        pendingBacklog.set(Math.max(0L, pending));
    }

    private void event(String event, String code) {
        registry.counter("vsl.quality.job.events",
                "event", event,
                "code", safeTag(code)).increment();
    }

    private static String safeTag(String value) {
        return value != null && SAFE_CODE.matcher(value).matches() ? value : "OTHER";
    }
}
