package com.vsl.quality.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.quality.landmark.VslmData;
import com.vsl.quality.landmark.VslmFormatException;
import com.vsl.quality.landmark.VslmParser;
import com.vsl.quality.storage.ClipArtifactStorage;
import com.vsl.quality.storage.InvalidClipArtifactException;
import com.vsl.quality.storage.QualityStorageException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

@Component
public final class QualityInspectionEngine {

    private final ClipArtifactStorage storage;
    private final VslmParser parser;
    private final QualityEvaluator evaluator;
    private final ClipRepository clips;
    private final SignDirectory signs;

    public QualityInspectionEngine(
            ClipArtifactStorage storage,
            VslmParser parser,
            QualityEvaluator evaluator,
            ClipRepository clips,
            SignDirectory signs) {
        this.storage = Objects.requireNonNull(storage);
        this.parser = Objects.requireNonNull(parser);
        this.evaluator = Objects.requireNonNull(evaluator);
        this.clips = Objects.requireNonNull(clips);
        this.signs = Objects.requireNonNull(signs);
    }

    // EARS[FR-008, FR-009]: Inspect raw collection artifacts without sign recognition.
    public QualityEvaluation inspect(Clip clip) {
        Objects.requireNonNull(clip);
        boolean signExists = clip.getSignId() != null && signs.exists(clip.getSignId());
        Optional<byte[]> payload;
        try {
            payload = readLandmarks(clip.getR2LandmarkKey());
        } catch (InvalidClipArtifactException exception) {
            return unparseable(clip, signExists, true);
        }
        if (payload.isEmpty()) {
            return unparseable(clip, signExists, false);
        }

        VslmData observed;
        try {
            observed = parser.parse(payload.orElseThrow());
        } catch (VslmFormatException exception) {
            return unparseable(clip, signExists, true);
        }

        ReferencePopulation population = referencePopulation(clip);
        return evaluator.evaluate(new QualityInspection(
                true,
                true,
                clip.getFrameCount(),
                observed.frameCount(),
                signExists,
                observed.timestampsMonotonic(),
                finiteOptional(observed.durationSeconds()),
                observed.trajectoryScore()), population.referenceCount(), population.measurements());
    }

    private QualityEvaluation unparseable(Clip clip, boolean signExists, boolean objectExists) {
        return evaluator.evaluate(new QualityInspection(
                objectExists, false, clip.getFrameCount(), null, signExists, false,
                OptionalDouble.empty(), OptionalDouble.empty()), List.of());
    }

    private Optional<byte[]> readLandmarks(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return storage.read(key, VslmParser.MAX_PAYLOAD_BYTES);
    }

    private ReferencePopulation referencePopulation(Clip observed) {
        if (observed.getId() == null || observed.getSignId() == null) {
            return new ReferencePopulation(0, List.of());
        }
        List<Clip> accepted = clips.findBySignIdAndQualityStatusAndIdNot(
                observed.getSignId(), Clip.QualityStatus.ACCEPTED, observed.getId());
        if (accepted.size() < QualityEvaluator.MIN_REFERENCE_COUNT) {
            return new ReferencePopulation(accepted.size(), List.of());
        }

        List<ReferenceMeasurement> measurements = new ArrayList<>(accepted.size());
        for (Clip reference : accepted) {
            JsonNode statistical = reference.getQualityMetrics() == null
                    ? null
                    : reference.getQualityMetrics().path("statistical");
            if (statistical == null || !statistical.isObject()) {
                continue;
            }
            double duration = statistical.path("observedDurationSeconds").asDouble(Double.NaN);
            double trajectory = statistical.path("observedTrajectoryScore").asDouble(Double.NaN);
            if (Double.isFinite(duration) && duration >= 0d
                    && Double.isFinite(trajectory) && trajectory >= 0d) {
                measurements.add(new ReferenceMeasurement(duration, trajectory));
            }
        }
        if (measurements.size() < QualityEvaluator.MIN_REFERENCE_COUNT) {
            return new ReferencePopulation(measurements.size(), List.of());
        }
        return new ReferencePopulation(measurements.size(), List.copyOf(measurements));
    }

    private static OptionalDouble finiteOptional(double value) {
        return Double.isFinite(value) && value >= 0d
                ? OptionalDouble.of(value)
                : OptionalDouble.empty();
    }

    private record ReferencePopulation(int referenceCount, List<ReferenceMeasurement> measurements) {
    }
}
