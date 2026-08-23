package com.vsl.quality.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsl.collection.entity.Clip;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;

class QualityEvaluatorTest {

    private final QualityEvaluator evaluator = new QualityEvaluator(new ObjectMapper());

    @Test
    void acceptsIntegrityValidClipAndSkipsStatisticsBelowTenReferences() {
        QualityEvaluation result = evaluator.evaluate(validInspection(2.0, 0.5), List.of(
                new ReferenceMeasurement(2.1, 0.6),
                new ReferenceMeasurement(1.9, 0.4)));

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.ACCEPTED);
        assertThat(result.metrics().path("integrity").path("objectExists").asBoolean()).isTrue();
        assertThat(result.metrics().path("statistical").path("referenceCount").asInt()).isEqualTo(2);
        assertThat(result.metrics().path("statistical").path("statisticalCheck").asText())
                .isEqualTo("SKIPPED_INSUFFICIENT_SAMPLE");
        assertThat(result.metrics().path("decisionSource").asText()).isEqualTo("AUTOMATED");
    }

    @Test
    void recordsAcceptedPopulationCountWithoutLoadingMeasurementsBelowThreshold() {
        QualityEvaluation result = evaluator.evaluate(validInspection(2.0, 0.5), 9, List.of());

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.ACCEPTED);
        assertThat(result.metrics().path("statistical").path("referenceCount").asInt()).isEqualTo(9);
        assertThat(result.metrics().path("statistical").path("statisticalCheck").asText())
                .isEqualTo("SKIPPED_INSUFFICIENT_SAMPLE");
    }

    @Test
    void zeroVarianceReferencePopulationTreatsDifferentDurationAsOutlier() {
        List<ReferenceMeasurement> references = java.util.stream.IntStream.range(0, 10)
                .mapToObj(ignored -> new ReferenceMeasurement(2.0, 0.5))
                .toList();

        QualityEvaluation result = evaluator.evaluate(validInspection(2.1, 0.5), references);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("statistical").path("durationOutlier").asBoolean()).isTrue();
        assertThat(result.metrics().path("statistical").path("trajectoryOutlier").asBoolean()).isFalse();
        assertThat(result.metrics().path("statistical").path("statisticalCheck").asText())
                .isEqualTo("FAILED_OUTLIER");
    }

    @Test
    void missingValidWristPairFailsIntegrity() {
        QualityInspection inspection = new QualityInspection(
                true, true, 60, 60, true, true,
                OptionalDouble.of(2.0), OptionalDouble.empty());

        QualityEvaluation result = evaluator.evaluate(inspection, List.of());

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("integrity").path("trajectoryAvailable").asBoolean()).isFalse();
    }

    @Test
    void nonMonotonicTimestampsFailIntegrity() {
        QualityInspection inspection = new QualityInspection(
                true, true, 60, 60, true, false,
                OptionalDouble.of(2.0), OptionalDouble.of(0.5));

        QualityEvaluation result = evaluator.evaluate(inspection, List.of());

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("integrity").path("timestampsMonotonic").asBoolean()).isFalse();
    }

    private static QualityInspection validInspection(double duration, double trajectory) {
        return new QualityInspection(
                true, true, 60, 60, true, true,
                OptionalDouble.of(duration), OptionalDouble.of(trajectory));
    }
}
