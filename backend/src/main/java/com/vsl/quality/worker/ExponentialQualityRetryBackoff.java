package com.vsl.quality.worker;

import org.springframework.stereotype.Component;

@Component
public final class ExponentialQualityRetryBackoff implements QualityRetryBackoff {

    private static final long INITIAL_DELAY_MILLIS = 250L;

    @Override
    public void pause(int completedAttempt) {
        long delay = INITIAL_DELAY_MILLIS * (1L << Math.max(0, completedAttempt - 1));
        try {
            Thread.sleep(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new QualityRetryInterruptedException();
        }
    }
}
