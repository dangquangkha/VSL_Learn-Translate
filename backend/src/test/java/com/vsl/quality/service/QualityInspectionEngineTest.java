package com.vsl.quality.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.quality.landmark.VslmFixture;
import com.vsl.quality.landmark.VslmParser;
import com.vsl.quality.storage.ClipArtifactStorage;
import com.vsl.quality.storage.InvalidClipArtifactException;
import com.vsl.quality.storage.QualityStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class QualityInspectionEngineTest {

    @Mock
    private ClipArtifactStorage storage;
    @Mock
    private ClipRepository clips;
    @Mock
    private SignDirectory signs;

    private QualityInspectionEngine engine;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        engine = new QualityInspectionEngine(
                storage, new VslmParser(mapper), new QualityEvaluator(mapper), clips, signs);
    }

    @Test
    void validPayloadProducesAcceptedDecision() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenReturn(Optional.of(VslmFixture.valid(0f, 1f, 2f)));
        when(signs.exists(7L)).thenReturn(true);
        when(clips.findBySignIdAndQualityStatusAndIdNot(7L, Clip.QualityStatus.ACCEPTED, 101L))
                .thenReturn(List.of());

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.ACCEPTED);
        assertThat(result.metrics().path("integrity").path("frameCountMatches").asBoolean()).isTrue();
    }

    @Test
    void missingLandmarkObjectProducesReviewDecisionWithoutRetryException() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenReturn(Optional.empty());
        when(signs.exists(7L)).thenReturn(true);

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("integrity").path("objectExists").asBoolean()).isFalse();
        assertThat(result.metrics().path("integrity").path("parseable").asBoolean()).isFalse();
    }

    @Test
    void malformedLandmarkObjectProducesReviewDecision() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenReturn(Optional.of(new byte[]{1, 2, 3}));
        when(signs.exists(7L)).thenReturn(true);

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("integrity").path("objectExists").asBoolean()).isTrue();
        assertThat(result.metrics().path("integrity").path("parseable").asBoolean()).isFalse();
    }

    @Test
    void oversizedLandmarkObjectProducesReviewDecisionWithoutRetry() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenThrow(new InvalidClipArtifactException("too large"));
        when(signs.exists(7L)).thenReturn(true);

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("integrity").path("objectExists").asBoolean()).isTrue();
        assertThat(result.metrics().path("integrity").path("parseable").asBoolean()).isFalse();
    }

    @Test
    void transientStorageFailureIsPropagatedForWorkerRetry() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenThrow(new QualityStorageException("R2 unavailable"));

        assertThatThrownBy(() -> engine.inspect(clip))
                .isInstanceOf(QualityStorageException.class);
    }

    @Test
    void declaredFrameCountMismatchProducesReviewDecision() {
        Clip clip = clip(60);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenReturn(Optional.of(VslmFixture.valid(0f, 1f, 2f)));
        when(signs.exists(7L)).thenReturn(true);

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.NEEDS_REVIEW);
        assertThat(result.metrics().path("integrity").path("storedFrameCount").asInt()).isEqualTo(3);
        assertThat(result.metrics().path("integrity").path("declaredFrameCount").asInt()).isEqualTo(60);
    }

    @Test
    void nineAcceptedReferencesSkipStatisticsWithoutReadingTheirArtifacts() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenReturn(Optional.of(VslmFixture.valid(0f, 1f, 2f)));
        when(signs.exists(7L)).thenReturn(true);
        when(clips.findBySignIdAndQualityStatusAndIdNot(7L, Clip.QualityStatus.ACCEPTED, 101L))
                .thenReturn(IntStream.range(0, 9).mapToObj(this::acceptedReference).toList());

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.metrics().path("statistical").path("referenceCount").asInt()).isEqualTo(9);
        assertThat(result.metrics().path("statistical").path("statisticalCheck").asText())
                .isEqualTo("SKIPPED_INSUFFICIENT_SAMPLE");
        verify(storage, times(1)).read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES);
    }

    @Test
    void sufficientPopulationUsesPersistedMeasurementsWithoutRereadingR2() {
        Clip clip = clip(3);
        when(storage.read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES))
                .thenReturn(Optional.of(VslmFixture.valid(0f, 1f, 2f)));
        when(signs.exists(7L)).thenReturn(true);
        when(clips.findBySignIdAndQualityStatusAndIdNot(7L, Clip.QualityStatus.ACCEPTED, 101L))
                .thenReturn(IntStream.range(0, 10).mapToObj(this::acceptedReference).toList());

        QualityEvaluation result = engine.inspect(clip);

        assertThat(result.decision()).isEqualTo(Clip.QualityStatus.ACCEPTED);
        assertThat(result.metrics().path("statistical").path("referenceCount").asInt()).isEqualTo(10);
        assertThat(result.metrics().path("statistical").path("statisticalCheck").asText())
                .isEqualTo("PASSED");
        verify(storage, times(1)).read("landmarks/P05/clip.vslm", VslmParser.MAX_PAYLOAD_BYTES);
    }

    private static Clip clip(int frameCount) {
        Clip clip = new Clip();
        ReflectionTestUtils.setField(clip, "id", 101L);
        clip.setParticipantId(5L);
        clip.setSignId(7L);
        clip.setLabel("xin_chao");
        clip.setR2LandmarkKey("landmarks/P05/clip.vslm");
        clip.setFrameCount(frameCount);
        return clip;
    }

    private Clip acceptedReference(int index) {
        Clip reference = new Clip();
        ReflectionTestUtils.setField(reference, "id", 200L + index);
        reference.setParticipantId(50L + index);
        reference.setSignId(7L);
        reference.setLabel("xin_chao");
        reference.setR2LandmarkKey("landmarks/P05/reference-" + index + ".vslm");
        reference.applyAutomatedQuality(Clip.QualityStatus.ACCEPTED,
                new ObjectMapper().createObjectNode()
                        .set("statistical", new ObjectMapper().createObjectNode()
                                .put("observedDurationSeconds", 2.0)
                                .put("observedTrajectoryScore", 1.0)));
        return reference;
    }
}
