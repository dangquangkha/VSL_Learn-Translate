package com.vsl.quality.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.entity.Participant;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.collection.repository.ParticipantRepository;
import com.vsl.common.api.ApiException;
import com.vsl.quality.dto.AdminClipDTO;
import com.vsl.quality.dto.QualityClipFilter;
import com.vsl.quality.storage.ClipArtifactStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminQualityServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-23T00:00:00Z");

    @Mock
    private ClipRepository clips;
    @Mock
    private ParticipantRepository participants;
    @Mock
    private ClipArtifactStorage storage;

    private AdminQualityService service;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper().findAndRegisterModules();
        service = new AdminQualityService(
                clips, participants, storage, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void reviewQueueReturnsShortLivedPrivateUrlsWithoutRawObjectKeys() {
        Clip clip = reviewClip();
        Participant participant = participant();
        when(clips.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(clip), PageRequest.of(0, 20), 1));
        when(participants.findById(5L)).thenReturn(Optional.of(participant));
        when(storage.presignGet("clips/P05/clip.webm", java.time.Duration.ofMinutes(15)))
                .thenReturn(new ClipArtifactStorage.PresignedDownload(
                        "https://signed.example/video", NOW.plusSeconds(900)));
        when(storage.presignGet("landmarks/P05/clip.vslm", java.time.Duration.ofMinutes(15)))
                .thenReturn(new ClipArtifactStorage.PresignedDownload(
                        "https://signed.example/landmark", NOW.plusSeconds(900)));

        AdminClipDTO result = service.list(
                new QualityClipFilter("NEEDS_REVIEW", null, null, null, null),
                PageRequest.of(0, 20)).getContent().getFirst();

        assertThat(result.participantCode()).isEqualTo("P05");
        assertThat(result.videoUrl()).isEqualTo("https://signed.example/video");
        assertThat(result.landmarkUrl()).isEqualTo("https://signed.example/landmark");
        assertThat(mapper.valueToTree(result).toString()).doesNotContain("clips/P05", "landmarks/P05");
    }

    @Test
    void adminCanRejectNeedsReviewClipWithReasonAndAuditIdentity() {
        Clip clip = reviewClip();
        when(clips.findByIdForUpdate(101L)).thenReturn(Optional.of(clip));
        when(clips.save(clip)).thenReturn(clip);
        when(participants.findById(5L)).thenReturn(Optional.of(participant()));
        stubPresignedUrls();

        AdminClipDTO result = service.review(101L, "REJECTED", "blurred landmarks", "admin@example.com");

        assertThat(result.qualityStatus()).isEqualTo(Clip.QualityStatus.REJECTED);
        assertThat(clip.getRejectionReason()).isEqualTo("blurred landmarks");
        assertThat(clip.getReviewedBy()).isEqualTo("admin@example.com");
        assertThat(clip.getReviewedAt()).isEqualTo(NOW);
        assertThat(clip.getQualityMetrics().path("decisionSource").asText()).isEqualTo("ADMIN");
    }

    @Test
    void rejectedDecisionRequiresReason() {
        Clip clip = reviewClip();
        when(clips.findByIdForUpdate(101L)).thenReturn(Optional.of(clip));

        assertThatThrownBy(() -> service.review(101L, "REJECTED", " ", "admin@example.com"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_REVIEW_DECISION"));
    }

    @Test
    void rejectionReasonCannotExceedDatabaseAuditLimit() {
        Clip clip = reviewClip();
        when(clips.findByIdForUpdate(101L)).thenReturn(Optional.of(clip));

        assertThatThrownBy(() -> service.review(
                101L, "REJECTED", "x".repeat(513), "admin@example.com"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_REVIEW_DECISION"));
    }

    @Test
    void onlyNeedsReviewClipCanBeReviewed() {
        Clip clip = reviewClip();
        clip.setQualityStatus(Clip.QualityStatus.ACCEPTED);
        when(clips.findByIdForUpdate(101L)).thenReturn(Optional.of(clip));

        assertThatThrownBy(() -> service.review(101L, "REJECTED", "bad", "admin@example.com"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_QUALITY_TRANSITION"));
    }

    private void stubPresignedUrls() {
        when(storage.presignGet(any(String.class), any(java.time.Duration.class)))
                .thenAnswer(invocation -> new ClipArtifactStorage.PresignedDownload(
                        "https://signed.example/object", NOW.plusSeconds(900)));
    }

    private Clip reviewClip() {
        Clip clip = new Clip();
        ReflectionTestUtils.setField(clip, "id", 101L);
        clip.setParticipantId(5L);
        clip.setSignId(7L);
        clip.setLabel("xin_chao");
        clip.setFrameCount(60);
        clip.setR2VideoKey("clips/P05/clip.webm");
        clip.setR2LandmarkKey("landmarks/P05/clip.vslm");
        clip.applyAutomatedQuality(Clip.QualityStatus.NEEDS_REVIEW,
                mapper.createObjectNode().put("detectorVersion", "quality-v1"));
        return clip;
    }

    private static Participant participant() {
        Participant participant = new Participant();
        ReflectionTestUtils.setField(participant, "id", 5L);
        participant.setParticipantCode("P05");
        return participant;
    }
}
