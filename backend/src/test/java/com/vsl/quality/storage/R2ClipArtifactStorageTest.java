package com.vsl.quality.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class R2ClipArtifactStorageTest {

    @Mock
    private S3Client client;
    @Mock
    private S3Presigner presigner;

    private R2ClipArtifactStorage storage;

    @BeforeEach
    void setUp() {
        storage = new R2ClipArtifactStorage(client, presigner, "private-test-bucket");
    }

    @Test
    void missingObjectReturnsEmptyWithoutDownload() {
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("missing").build());

        Optional<byte[]> result = storage.read("landmarks/P05/missing.vslm", 1024);

        assertThat(result).isEmpty();
        verify(client, never()).getObject(any(GetObjectRequest.class));
    }

    @Test
    void readsPrivateObjectAfterBoundedHeadCheck() {
        byte[] payload = new byte[]{1, 2, 3};
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().contentLength(3L).build());
        when(client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(payload));

        assertThat(storage.read("landmarks/P05/clip.vslm", 1024)).contains(payload);
    }

    @Test
    void oversizedObjectIsRejectedBeforeDownload() {
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().contentLength(2048L).build());

        assertThatThrownBy(() -> storage.read("landmarks/P05/large.vslm", 1024))
                .isInstanceOf(InvalidClipArtifactException.class);
        verify(client, never()).getObject(any(GetObjectRequest.class));
    }

    @Test
    void mutatedObjectCannotExceedBoundBetweenHeadAndGet() {
        byte[] payload = new byte[1025];
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().contentLength(3L).build());
        when(client.getObject(any(GetObjectRequest.class)))
                .thenReturn(response(payload));

        assertThatThrownBy(() -> storage.read("landmarks/P05/mutated.vslm", 1024))
                .isInstanceOf(InvalidClipArtifactException.class);
    }

    @Test
    void operationalS3FailureIsSanitizedAsTransientStorageFailure() {
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(S3Exception.builder().statusCode(503).message("upstream details").build());

        assertThatThrownBy(() -> storage.read("landmarks/P05/clip.vslm", 1024))
                .isInstanceOf(QualityStorageException.class)
                .hasMessage("Clip storage is unavailable");
    }

    @Test
    void networkSdkFailureIsSanitizedAsTransientStorageFailure() {
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(SdkClientException.create("connection details"));

        assertThatThrownBy(() -> storage.read("landmarks/P05/clip.vslm", 1024))
                .isInstanceOf(QualityStorageException.class)
                .hasMessage("Clip storage is unavailable");
    }

    private static ResponseInputStream<GetObjectResponse> response(byte[] payload) {
        return new ResponseInputStream<>(GetObjectResponse.builder().build(),
                AbortableInputStream.create(new ByteArrayInputStream(payload)));
    }
}
