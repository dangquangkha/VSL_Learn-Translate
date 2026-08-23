package com.vsl.quality.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vsl.collection.entity.Clip;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

@Component
public final class QualityEvaluator {

    public static final String DETECTOR_VERSION = "quality-v1";
    public static final int MIN_REFERENCE_COUNT = 10;
    private static final double OUTLIER_Z_THRESHOLD = 3d;

    private final ObjectMapper objectMapper;

    public QualityEvaluator(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    // EARS[FR-008, FR-009]: Produce an auditable automated quality decision.
    public QualityEvaluation evaluate(QualityInspection inspection, List<ReferenceMeasurement> references) {
        Objects.requireNonNull(references);
        return evaluate(inspection, references.size(), references);
    }

    public QualityEvaluation evaluate(
            QualityInspection inspection,
            int referenceCount,
            List<ReferenceMeasurement> references) {
        Objects.requireNonNull(inspection);
        List<ReferenceMeasurement> safeReferences = List.copyOf(Objects.requireNonNull(references));
        safeReferences.forEach(QualityEvaluator::requireFiniteReference);
        if (referenceCount < 0 || (referenceCount >= MIN_REFERENCE_COUNT
                && safeReferences.size() != referenceCount)) {
            throw new IllegalArgumentException("referenceCount must match loaded statistical measurements");
        }

        boolean frameCountMatches = inspection.declaredFrameCount() != null
                && inspection.declaredFrameCount() > 0
                && inspection.declaredFrameCount().equals(inspection.storedFrameCount());
        boolean durationAvailable = finiteNonNegative(inspection.durationSeconds());
        boolean trajectoryAvailable = finiteNonNegative(inspection.trajectoryScore());
        boolean integrityPassed = inspection.objectExists()
                && inspection.parseable()
                && frameCountMatches
                && inspection.signExists()
                && inspection.timestampsMonotonic()
                && durationAvailable
                && trajectoryAvailable;

        ObjectNode metrics = objectMapper.createObjectNode();
        metrics.put("detectorVersion", DETECTOR_VERSION);
        ObjectNode integrity = metrics.putObject("integrity");
        integrity.put("objectExists", inspection.objectExists());
        integrity.put("parseable", inspection.parseable());
        putNullable(integrity, "storedFrameCount", inspection.storedFrameCount());
        putNullable(integrity, "declaredFrameCount", inspection.declaredFrameCount());
        integrity.put("frameCountMatches", frameCountMatches);
        integrity.put("signExists", inspection.signExists());
        integrity.put("timestampsMonotonic", inspection.timestampsMonotonic());
        integrity.put("durationAvailable", durationAvailable);
        integrity.put("trajectoryAvailable", trajectoryAvailable);
        integrity.put("passed", integrityPassed);

        ObjectNode statistical = metrics.putObject("statistical");
        statistical.put("referenceCount", referenceCount);
        statistical.put("outlierThresholdAbsoluteZ", OUTLIER_Z_THRESHOLD);
        putOptional(statistical, "observedDurationSeconds", inspection.durationSeconds());
        putOptional(statistical, "observedTrajectoryScore", inspection.trajectoryScore());

        boolean statisticalOutlier = false;
        if (!integrityPassed) {
            statistical.put("statisticalCheck", "SKIPPED_INTEGRITY_FAILED");
            putSkippedScores(statistical);
        } else if (referenceCount < MIN_REFERENCE_COUNT) {
            statistical.put("statisticalCheck", "SKIPPED_INSUFFICIENT_SAMPLE");
            putSkippedScores(statistical);
        } else {
            ZScore duration = zScore(inspection.durationSeconds().orElseThrow(),
                    safeReferences.stream().mapToDouble(ReferenceMeasurement::durationSeconds).toArray());
            ZScore trajectory = zScore(inspection.trajectoryScore().orElseThrow(),
                    safeReferences.stream().mapToDouble(ReferenceMeasurement::trajectoryScore).toArray());
            putZScore(statistical, "duration", duration);
            putZScore(statistical, "trajectory", trajectory);
            statisticalOutlier = duration.outlier() || trajectory.outlier();
            statistical.put("statisticalCheck", statisticalOutlier ? "FAILED_OUTLIER" : "PASSED");
        }

        Clip.QualityStatus decision = integrityPassed && !statisticalOutlier
                ? Clip.QualityStatus.ACCEPTED
                : Clip.QualityStatus.NEEDS_REVIEW;
        metrics.put("decisionSource", "AUTOMATED");
        metrics.put("decision", decision.name());
        return new QualityEvaluation(decision, metrics);
    }

    private static ZScore zScore(double observed, double[] references) {
        double mean = java.util.Arrays.stream(references).average().orElseThrow();
        double squaredDeviation = 0d;
        for (double reference : references) {
            double delta = reference - mean;
            squaredDeviation += delta * delta;
        }
        double standardDeviation = Math.sqrt(squaredDeviation / references.length);
        if (standardDeviation == 0d) {
            return Double.compare(observed, mean) == 0
                    ? new ZScore(OptionalDouble.of(0d), false, true)
                    : new ZScore(OptionalDouble.empty(), true, true);
        }
        double value = (observed - mean) / standardDeviation;
        return new ZScore(OptionalDouble.of(value), Math.abs(value) > OUTLIER_Z_THRESHOLD, false);
    }

    private static void putZScore(ObjectNode target, String prefix, ZScore score) {
        putOptional(target, prefix + "ZScore", score.value());
        target.put(prefix + "Outlier", score.outlier());
        target.put(prefix + "ZeroVariance", score.zeroVariance());
    }

    private static void putSkippedScores(ObjectNode target) {
        target.putNull("durationZScore");
        target.put("durationOutlier", false);
        target.put("durationZeroVariance", false);
        target.putNull("trajectoryZScore");
        target.put("trajectoryOutlier", false);
        target.put("trajectoryZeroVariance", false);
    }

    private static void putOptional(ObjectNode target, String field, OptionalDouble value) {
        if (value != null && value.isPresent() && Double.isFinite(value.orElseThrow())) {
            target.put(field, value.orElseThrow());
        } else {
            target.putNull(field);
        }
    }

    private static void putNullable(ObjectNode target, String field, Integer value) {
        if (value == null) {
            target.putNull(field);
        } else {
            target.put(field, value);
        }
    }

    private static boolean finiteNonNegative(OptionalDouble value) {
        return value != null && value.isPresent()
                && Double.isFinite(value.orElseThrow()) && value.orElseThrow() >= 0d;
    }

    private static void requireFiniteReference(ReferenceMeasurement reference) {
        if (reference == null || !Double.isFinite(reference.durationSeconds())
                || reference.durationSeconds() < 0d
                || !Double.isFinite(reference.trajectoryScore())
                || reference.trajectoryScore() < 0d) {
            throw new IllegalArgumentException("Reference measurements must be finite and non-negative");
        }
    }

    private record ZScore(OptionalDouble value, boolean outlier, boolean zeroVariance) {
    }
}
