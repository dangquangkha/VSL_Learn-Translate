package com.vsl.collection;

import com.vsl.collection.dto.ClipMetadataRequest;
import com.vsl.collection.dto.ParticipantCreateRequest;
import com.vsl.collection.dto.ParticipantResponse;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.entity.Participant;
import com.vsl.collection.entity.RecordingSession;
import com.vsl.collection.event.ClipUploadCompletedEvent;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.collection.repository.ConsentRepository;
import com.vsl.collection.repository.ParticipantRepository;
import com.vsl.collection.repository.RecordingSessionRepository;
import com.vsl.collection.service.ClipUploadReservationService;
import com.vsl.collection.service.CollectionService;
import com.vsl.collection.service.ParticipantCapabilityService;
import com.vsl.common.api.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollectionQualityEventTest {

    private static final UUID UPLOAD_ID = UUID.fromString("45d8ee4d-0c71-48c0-9db3-20863f4a4b2f");

    @Mock
    private ParticipantRepository participants;
    @Mock
    private ConsentRepository consents;
    @Mock
    private RecordingSessionRepository sessions;
    @Mock
    private ClipRepository clips;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private ClipUploadReservationService uploadReservations;
    @Mock
    private ParticipantCapabilityService capabilities;

    @Test
    void registeringPairedMetadataConsumesIntentAndPublishesQualityEvent() {
        RecordingSession session = session();
        when(uploadReservations.consumePair(
                UPLOAD_ID,
                "clips/P05/45d8ee4d.webm",
                "landmarks/P05/45d8ee4d.bin",
                "P05", "participant-capability", "SES-05", 7L))
                .thenReturn(new ClipUploadReservationService.ConsumedUpload(5L, 9L));
        when(sessions.findById(9L)).thenReturn(java.util.Optional.of(session));
        when(clips.save(any(Clip.class))).thenAnswer(invocation -> {
            Clip clip = invocation.getArgument(0);
            ReflectionTestUtils.setField(clip, "id", 101L);
            return clip;
        });
        CollectionService service = service();

        service.recordClipMetadata(request(), "participant-capability");

        verify(events).publishEvent(new ClipUploadCompletedEvent(101L));
        verify(uploadReservations).consumePair(
                UPLOAD_ID,
                "clips/P05/45d8ee4d.webm",
                "landmarks/P05/45d8ee4d.bin",
                "P05", "participant-capability", "SES-05", 7L);
    }

    @Test
    void invalidPairLeavesClipAndQualityJobUncreated() {
        when(uploadReservations.consumePair(
                any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new ApiException(
                        org.springframework.http.HttpStatus.BAD_REQUEST,
                        "INVALID_CLIP_UPLOAD_INTENT", "Upload pair is invalid"));
        CollectionService service = service();

        assertThatThrownBy(() -> service.recordClipMetadata(request(), "participant-capability"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_CLIP_UPLOAD_INTENT"));

        verify(clips, never()).save(any(Clip.class));
        verify(events, never()).publishEvent(any());
    }

    @Test
    void participantRegistrationReturnsCapabilityOnceAndPersistsOnlyItsHash() {
        ParticipantCapabilityService.IssuedCapability issued =
                new ParticipantCapabilityService.IssuedCapability(
                        "one-time-participant-capability", "b".repeat(64));
        when(capabilities.issue()).thenReturn(issued);
        when(participants.save(any(Participant.class))).thenAnswer(invocation -> {
            Participant participant = invocation.getArgument(0);
            ReflectionTestUtils.setField(participant, "id", 5L);
            return participant;
        });
        CollectionService service = service();

        ParticipantResponse response = service.registerParticipant(new ParticipantCreateRequest());

        assertThat(response.getParticipantCapability())
                .isEqualTo("one-time-participant-capability");
        org.mockito.ArgumentCaptor<Participant> captor =
                org.mockito.ArgumentCaptor.forClass(Participant.class);
        verify(participants).save(captor.capture());
        assertThat(captor.getValue().getUploadCapabilityHash()).isEqualTo("b".repeat(64));
    }

    private CollectionService service() {
        return new CollectionService(
                participants, consents, sessions, clips, events, uploadReservations, capabilities);
    }

    private static RecordingSession session() {
        RecordingSession session = new RecordingSession();
        ReflectionTestUtils.setField(session, "id", 9L);
        session.setSessionCode("SES-05");
        session.setParticipantId(5L);
        session.setStatus(RecordingSession.Status.ACTIVE);
        return session;
    }

    private static ClipMetadataRequest request() {
        ClipMetadataRequest request = new ClipMetadataRequest();
        request.setUploadId(UPLOAD_ID);
        request.setSessionCode("SES-05");
        request.setParticipantCode("P05");
        request.setSignId(7L);
        request.setLabel("xin_chao");
        request.setR2VideoKey("clips/P05/45d8ee4d.webm");
        request.setR2LandmarkKey("landmarks/P05/45d8ee4d.bin");
        request.setDurationSeconds(2.0);
        request.setFrameCount(60);
        request.setFps(30.0);
        return request;
    }
}
