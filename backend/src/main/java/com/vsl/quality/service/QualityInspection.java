package com.vsl.quality.service;

import java.util.OptionalDouble;

public record QualityInspection(
        boolean objectExists,
        boolean parseable,
        Integer declaredFrameCount,
        Integer storedFrameCount,
        boolean signExists,
        boolean timestampsMonotonic,
        OptionalDouble durationSeconds,
        OptionalDouble trajectoryScore) {
}
