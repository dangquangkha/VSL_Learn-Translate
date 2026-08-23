package com.vsl.quality.landmark;

import java.util.OptionalDouble;

public record VslmData(
        int frameCount,
        int labelIndex,
        boolean timestampsMonotonic,
        double durationSeconds,
        OptionalDouble trajectoryScore) {
}
