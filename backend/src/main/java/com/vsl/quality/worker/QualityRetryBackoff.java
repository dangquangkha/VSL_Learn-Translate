package com.vsl.quality.worker;

public interface QualityRetryBackoff {

    void pause(int completedAttempt);
}
