package com.vsl.collection;

import com.vsl.collection.entity.ClipUploadReservation;
import com.vsl.collection.entity.Participant;
import com.vsl.collection.entity.RecordingSession;
import com.vsl.collection.repository.ClipUploadReservationRepository;
import com.vsl.collection.repository.ParticipantRepository;
import com.vsl.collection.repository.RecordingSessionRepository;
import com.vsl.collection.service.ClipUploadReservationService;
import com.vsl.collection.service.ParticipantCapabilityService;
import com.vsl.common.api.ApiException;
import com.vsl.quality.service.SignDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClipUploadReservationServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-23T00:00:00Z");
    private static final String CAPABILITY = "participant-capability";
    private static final UUID UPLOAD_ID = UUID.fromString("45d8ee4d-0c71-48c0-9db3-20863f4a4b2f");

    @Mock
    private ClipUploadReservationRepository reservations;
    @Mock
    private ParticipantRepository participants;
    @Mock
    private RecordingSessionRepository sessions;
    @Mock
    private SignDirectory signs;
    @Mock
    private ParticipantCapabilityService capabilities;

    private ClipUploadReservationService service;
    private Participant participant;
    private RecordingSession session;

    @BeforeEach
    void setUp() {
        participant = new Participant();
        ReflectionTestUtils.setField(participant, "id", 5L);
        participant.setParticipantCode("P05");
        participant.setUploadCapabilityHash("a".repeat(64));

        session = new RecordingSession();
        ReflectionTestUtils.setField(session, "id", 9L);
        session.setSessionCode("SES-05");
        session.setParticipantId(5L);
        session.setStatus(RecordingSession.Status.ACTIVE);

        service = new ClipUploadReservationService(
                reservations, participants, sessions, signs, capabilities,
                Clock.fixed(NOW, ZoneOffset.UTC));

        lenient().when(participants.findByParticipantCode("P05")).thenReturn(Optional.of(participant));
        lenient().when(capabilities.matches(CAPABILITY, "a".repeat(64))).thenReturn(true);
        lenient().when(sessions.findById(9L)).thenReturn(Optional.of(session));
        lenient().when(sessions.findBySessionCode("SES-05")).thenReturn(Optional.of(session));
        lenient().when(signs.exists(7L)).thenReturn(true);
        lenient().when(reservations.save(any(ClipUploadReservation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(reservations.saveAndFlush(any(ClipUploadReservation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void bindsVideoAndLandmarkToOneParticipantSessionSignPairAndConsumesAtomically() {
        when(reservations.findByIdForUpdate(UPLOAD_ID))
                .thenReturn(Optional.empty());

        ClipUploadReservationService.IssuedReservation video = service.reserve(
                UPLOAD_ID, "clips/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.webm", "P05", CAPABILITY,
                9L, 7L, "VIDEO", NOW.plusSeconds(900));
        ClipUploadReservation pair = video.reservation();
        when(reservations.findByIdForUpdate(UPLOAD_ID)).thenReturn(Optional.of(pair));

        ClipUploadReservationService.IssuedReservation landmark = service.reserve(
                UPLOAD_ID, "landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin", "P05", CAPABILITY,
                9L, 7L, "LANDMARK", NOW.plusSeconds(900));
        ClipUploadReservationService.ConsumedUpload consumed = service.consumePair(
                UPLOAD_ID,
                "clips/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.webm",
                "landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin",
                "P05", CAPABILITY, "SES-05", 7L);

        assertThat(video.uploadId()).isEqualTo(UPLOAD_ID);
        assertThat(landmark.expiresAt()).isEqualTo(NOW.plusSeconds(900));
        assertThat(pair.getVideoR2Key())
                .isEqualTo("clips/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.webm");
        assertThat(pair.getLandmarkR2Key())
                .isEqualTo("landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin");
        assertThat(pair.getConsumedAt()).isEqualTo(NOW);
        assertThat(consumed.participantId()).isEqualTo(5L);
        assertThat(consumed.sessionId()).isEqualTo(9L);
    }

    @Test
    void rejectsCrossSessionPairAndBadCapabilityWithoutConsuming() {
        ClipUploadReservation pair = ClipUploadReservation.pending(
                UPLOAD_ID, 5L, 9L, 7L, NOW, NOW.plusSeconds(900));
        pair.issue(ClipUploadReservation.Target.VIDEO,
                "clips/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.webm");
        pair.issue(ClipUploadReservation.Target.LANDMARK,
                "landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin");
        when(reservations.findByIdForUpdate(UPLOAD_ID)).thenReturn(Optional.of(pair));

        RecordingSession otherSession = new RecordingSession();
        ReflectionTestUtils.setField(otherSession, "id", 10L);
        otherSession.setSessionCode("SES-OTHER");
        otherSession.setParticipantId(5L);
        otherSession.setStatus(RecordingSession.Status.ACTIVE);
        when(sessions.findById(10L)).thenReturn(Optional.of(otherSession));

        assertThatThrownBy(() -> service.reserve(
                UPLOAD_ID,
                "landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin",
                "P05", CAPABILITY,
                10L, 7L, "LANDMARK", NOW.plusSeconds(900)))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_CLIP_UPLOAD_INTENT"));

        when(capabilities.matches("wrong", "a".repeat(64))).thenReturn(false);
        assertThatThrownBy(() -> service.consumePair(
                UPLOAD_ID,
                "clips/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.webm",
                "landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin",
                "P05", "wrong", "SES-05", 7L))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_PARTICIPANT_CAPABILITY"));
        assertThat(pair.getConsumedAt()).isNull();
    }
}
