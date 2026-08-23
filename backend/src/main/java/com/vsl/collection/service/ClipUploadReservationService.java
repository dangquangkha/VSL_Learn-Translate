package com.vsl.collection.service;

import com.vsl.collection.entity.ClipUploadReservation;
import com.vsl.collection.entity.Participant;
import com.vsl.collection.entity.RecordingSession;
import com.vsl.collection.repository.ClipUploadReservationRepository;
import com.vsl.collection.repository.ParticipantRepository;
import com.vsl.collection.repository.RecordingSessionRepository;
import com.vsl.common.api.ApiException;
import com.vsl.quality.service.SignDirectory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class ClipUploadReservationService {

    private static final Duration MAX_TTL = Duration.ofMinutes(15);

    private final ClipUploadReservationRepository reservations;
    private final ParticipantRepository participants;
    private final RecordingSessionRepository sessions;
    private final SignDirectory signs;
    private final ParticipantCapabilityService capabilities;
    private final Clock clock;

    public ClipUploadReservationService(
            ClipUploadReservationRepository reservations,
            ParticipantRepository participants,
            RecordingSessionRepository sessions,
            SignDirectory signs,
            ParticipantCapabilityService capabilities,
            Clock clock) {
        this.reservations = Objects.requireNonNull(reservations);
        this.participants = Objects.requireNonNull(participants);
        this.sessions = Objects.requireNonNull(sessions);
        this.signs = Objects.requireNonNull(signs);
        this.capabilities = Objects.requireNonNull(capabilities);
        this.clock = Objects.requireNonNull(clock);
    }

    // EARS[FR-008, NFR-002]: Each URL is scoped to one anonymous participant capability and clip intent.
    @Transactional
    public IssuedReservation reserve(
            UUID uploadId,
            String r2Key,
            String participantCode,
            String participantCapability,
            Long sessionId,
            Long signId,
            String target,
            Instant requestedExpiresAt) {
        UUID pairId = Objects.requireNonNull(uploadId, "uploadId");
        ClipUploadReservation.Target parsedTarget = parseTarget(target);
        AuthorizedIntent intent = authorizeBySessionId(
                participantCode, participantCapability, sessionId, signId);
        Instant now = clock.instant();
        requireValidExpiry(now, requestedExpiresAt);
        String expectedKey = R2KeyFormatter.formatUploadKey(
                participantCode, parsedTarget.name(), pairId.toString());
        if (!expectedKey.equals(r2Key)) {
            throw invalidIntent();
        }

        Optional<ClipUploadReservation> existing = reservations.findByIdForUpdate(pairId);
        ClipUploadReservation reservation;
        if (existing.isPresent()) {
            reservation = existing.orElseThrow();
            if (!reservation.matchesIntent(
                    intent.participantId(), intent.sessionId(), intent.signId(), now)) {
                throw invalidIntent();
            }
        } else {
            reservation = ClipUploadReservation.pending(
                    pairId,
                    intent.participantId(),
                    intent.sessionId(),
                    intent.signId(),
                    now,
                    requestedExpiresAt);
        }

        try {
            reservation.issue(parsedTarget, r2Key);
            reservation = reservations.saveAndFlush(reservation);
        } catch (IllegalArgumentException | IllegalStateException | DataIntegrityViolationException exception) {
            throw invalidIntent();
        }
        return new IssuedReservation(pairId, reservation.getExpiresAt(), reservation);
    }

    // EARS[FR-008]: Both artifacts from the same intent are consumed together in the clip transaction.
    @Transactional
    public ConsumedUpload consumePair(
            UUID uploadId,
            String videoR2Key,
            String landmarkR2Key,
            String participantCode,
            String participantCapability,
            String sessionCode,
            Long signId) {
        if (uploadId == null || isBlank(videoR2Key) || isBlank(landmarkR2Key)) {
            throw invalidIntent();
        }
        AuthorizedIntent intent = authorizeBySessionCode(
                participantCode, participantCapability, sessionCode, signId);
        String expectedVideoKey = R2KeyFormatter.formatUploadKey(
                participantCode, ClipUploadReservation.Target.VIDEO.name(), uploadId.toString());
        String expectedLandmarkKey = R2KeyFormatter.formatUploadKey(
                participantCode, ClipUploadReservation.Target.LANDMARK.name(), uploadId.toString());
        if (!expectedVideoKey.equals(videoR2Key) || !expectedLandmarkKey.equals(landmarkR2Key)) {
            throw invalidIntent();
        }

        ClipUploadReservation reservation = reservations.findByIdForUpdate(uploadId)
                .orElseThrow(ClipUploadReservationService::invalidIntent);
        Instant now = clock.instant();
        if (!reservation.canConsume(
                videoR2Key,
                landmarkR2Key,
                intent.participantId(),
                intent.sessionId(),
                intent.signId(),
                now)) {
            throw invalidIntent();
        }
        reservation.consume(now);
        reservations.save(reservation);
        return new ConsumedUpload(intent.participantId(), intent.sessionId());
    }

    private AuthorizedIntent authorizeBySessionId(
            String participantCode,
            String participantCapability,
            Long sessionId,
            Long signId) {
        Participant participant = requireParticipantCapability(
                participantCode, participantCapability);
        if (sessionId == null || sessionId <= 0) {
            throw invalidIntent();
        }
        RecordingSession session = sessions.findById(sessionId)
                .orElseThrow(ClipUploadReservationService::invalidIntent);
        return requireIntent(participant, session, signId);
    }

    private AuthorizedIntent authorizeBySessionCode(
            String participantCode,
            String participantCapability,
            String sessionCode,
            Long signId) {
        Participant participant = requireParticipantCapability(
                participantCode, participantCapability);
        if (isBlank(sessionCode)) {
            throw invalidIntent();
        }
        RecordingSession session = sessions.findBySessionCode(sessionCode)
                .orElseThrow(ClipUploadReservationService::invalidIntent);
        return requireIntent(participant, session, signId);
    }

    private Participant requireParticipantCapability(
            String participantCode,
            String participantCapability) {
        if (isBlank(participantCode)) {
            throw invalidCapability();
        }
        Participant participant = participants.findByParticipantCode(participantCode)
                .orElseThrow(ClipUploadReservationService::invalidCapability);
        if (!capabilities.matches(
                participantCapability, participant.getUploadCapabilityHash())) {
            throw invalidCapability();
        }
        return participant;
    }

    private AuthorizedIntent requireIntent(
            Participant participant,
            RecordingSession session,
            Long signId) {
        if (!Objects.equals(session.getParticipantId(), participant.getId())
                || session.getStatus() != RecordingSession.Status.ACTIVE
                || !signs.exists(signId)) {
            throw invalidIntent();
        }
        return new AuthorizedIntent(participant.getId(), session.getId(), signId);
    }

    private static ClipUploadReservation.Target parseTarget(String value) {
        try {
            return ClipUploadReservation.Target.valueOf(
                    value == null ? "" : value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw invalidIntent();
        }
    }

    private static void requireValidExpiry(Instant now, Instant expiresAt) {
        if (expiresAt == null || !expiresAt.isAfter(now)
                || expiresAt.isAfter(now.plus(MAX_TTL))) {
            throw invalidIntent();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static ApiException invalidCapability() {
        return new ApiException(
                HttpStatus.FORBIDDEN,
                "INVALID_PARTICIPANT_CAPABILITY",
                "Participant upload capability is invalid");
    }

    private static ApiException invalidIntent() {
        return new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CLIP_UPLOAD_INTENT",
                "Clip upload pair is missing, expired, consumed, or does not match its intent");
    }

    private record AuthorizedIntent(Long participantId, Long sessionId, Long signId) {
    }

    public record IssuedReservation(
            UUID uploadId,
            Instant expiresAt,
            ClipUploadReservation reservation) {
    }

    public record ConsumedUpload(Long participantId, Long sessionId) {
    }
}
