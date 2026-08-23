package com.vsl.collection;

import com.vsl.collection.dto.UploadUrlRequest;
import com.vsl.collection.dto.UploadUrlResponse;
import com.vsl.collection.entity.ClipUploadReservation;
import com.vsl.collection.service.ClipUploadReservationService;
import com.vsl.collection.service.R2StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class R2StorageReservationTest {

    private static final Instant NOW = Instant.parse("2026-08-23T00:00:00Z");
    private static final UUID UPLOAD_ID = UUID.fromString("45d8ee4d-0c71-48c0-9db3-20863f4a4b2f");

    @Mock
    private S3Presigner presigner;
    @Mock
    private PresignedPutObjectRequest presignedRequest;
    @Mock
    private ClipUploadReservationService reservations;

    private R2StorageService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new R2StorageService(
                presigner, reservations, Clock.fixed(NOW, ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "bucketName", "private-test-bucket");
        when(presigner.presignPutObject(any(PutObjectPresignRequest.class)))
                .thenReturn(presignedRequest);
        when(presignedRequest.url()).thenReturn(URI.create("https://signed.example/upload").toURL());
    }

    @Test
    void issuingLandmarkPutUrlBindsPairIntentAndSignsWriteOnceHeader() {
        UploadUrlRequest request = new UploadUrlRequest(
                9L, "P05", 7L, "application/octet-stream", "LANDMARK");
        request.setUploadId(UPLOAD_ID);
        ClipUploadReservation pair = ClipUploadReservation.pending(
                UPLOAD_ID, 5L, 9L, 7L, NOW, NOW.plusSeconds(900));
        when(reservations.reserve(
                any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new ClipUploadReservationService.IssuedReservation(
                        UPLOAD_ID, NOW.plusSeconds(900), pair));

        UploadUrlResponse response = service.generatePresignedUploadUrl(
                request, "participant-capability");

        assertThat(response.getUploadId()).isEqualTo(UPLOAD_ID);
        assertThat(response.getR2Key())
                .isEqualTo("landmarks/P05/45d8ee4d-0c71-48c0-9db3-20863f4a4b2f.bin");
        assertThat(response.getExpiresInSeconds()).isEqualTo(900L);
        assertThat(response.getRequiredHeaders())
                .containsEntry("Content-Type", "application/octet-stream")
                .containsEntry("If-None-Match", "*");
        verify(reservations).reserve(
                UPLOAD_ID, response.getR2Key(), "P05", "participant-capability",
                9L, 7L, "LANDMARK", NOW.plusSeconds(900));

        ArgumentCaptor<PutObjectPresignRequest> captor =
                ArgumentCaptor.forClass(PutObjectPresignRequest.class);
        verify(presigner).presignPutObject(captor.capture());
        assertThat(captor.getValue().putObjectRequest().overrideConfiguration())
                .hasValueSatisfying(configuration -> assertThat(configuration.headers())
                        .containsEntry("If-None-Match", java.util.List.of("*")));
        try (S3Presigner actualPresigner = S3Presigner.builder()
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test-access-key", "test-secret-key")))
                .build()) {
            PresignedPutObjectRequest actual = actualPresigner.presignPutObject(captor.getValue());
            assertThat(actual.signedHeaders()).anySatisfy((name, values) -> {
                if (name.equalsIgnoreCase("If-None-Match")) {
                    assertThat(values).containsExactly("*");
                }
            });
            assertThat(actual.signedHeaders().keySet())
                    .anyMatch(name -> name.equalsIgnoreCase("If-None-Match"));
        }
    }
}
