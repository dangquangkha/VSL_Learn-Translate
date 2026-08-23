package com.vsl.collection.service;

import com.vsl.collection.dto.UploadUrlRequest;
import com.vsl.collection.dto.UploadUrlResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// EARS[FR-001, FR-002, FR-005, NFR-002]: R2 Storage Service handling Presigned PUT & GET URL generation
@Service
public class R2StorageService {

    private final S3Presigner s3Presigner;
    private final ClipUploadReservationService reservations;
    private final Clock clock;

    @Value("${r2.bucket-name:vsl-data}")
    private String bucketName;

    public R2StorageService(
            S3Presigner s3Presigner,
            ClipUploadReservationService reservations,
            Clock clock) {
        this.s3Presigner = Objects.requireNonNull(s3Presigner);
        this.reservations = Objects.requireNonNull(reservations);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional
    public UploadUrlResponse generatePresignedUploadUrl(
            UploadUrlRequest request,
            String participantCapability) {
        if (request.getParticipantCode() == null || request.getParticipantCode().isBlank()) {
            throw new IllegalArgumentException("INVALID_PARTICIPANT_CODE");
        }

        String target = request.getTarget() == null
                ? "" : request.getTarget().trim().toUpperCase(Locale.ROOT);
        if (!"VIDEO".equals(target) && !"LANDMARK".equals(target)) {
            throw new IllegalArgumentException("INVALID_UPLOAD_TARGET");
        }

        UUID uploadId = request.getUploadId() == null ? UUID.randomUUID() : request.getUploadId();
        String r2Key = R2KeyFormatter.formatUploadKey(
                request.getParticipantCode(), target, uploadId.toString());
        String contentType = (request.getFileType() != null && !request.getFileType().isBlank())
                ? request.getFileType()
                : ("LANDMARK".equals(target) ? "application/octet-stream" : "video/webm");

        Instant now = clock.instant();
        ClipUploadReservationService.IssuedReservation reservation = reservations.reserve(
                uploadId,
                r2Key,
                request.getParticipantCode(),
                participantCapability,
                request.getSessionId(),
                request.getSignId(),
                target,
                now.plus(Duration.ofMinutes(15)));
        Duration signatureDuration = Duration.between(now, reservation.expiresAt());
        if (signatureDuration.isZero() || signatureDuration.isNegative()) {
            throw new IllegalArgumentException("INVALID_UPLOAD_EXPIRY");
        }

        // Bind exact Content-Type header into S3 PutObjectRequest signature (FR-002 Option A)
        PutObjectRequest objectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(r2Key)
                .contentType(contentType)
                .overrideConfiguration(configuration ->
                        configuration.putHeader("If-None-Match", "*"))
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(signatureDuration)
                .putObjectRequest(objectRequest)
                .build();

        PresignedPutObjectRequest presignedRequest = s3Presigner.presignPutObject(presignRequest);
        String uploadUrl = presignedRequest.url().toString();

        return new UploadUrlResponse(
                uploadId,
                uploadUrl,
                r2Key,
                signatureDuration.toSeconds(),
                Map.of(
                        "Content-Type", contentType,
                        "If-None-Match", "*"));
    }

    public String generatePresignedViewUrl(String r2Key) {
        GetObjectRequest objectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(r2Key)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(objectRequest)
                .build();

        PresignedGetObjectRequest presignedRequest = s3Presigner.presignGetObject(presignRequest);
        return presignedRequest.url().toString();
    }
}
