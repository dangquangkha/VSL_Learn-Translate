package com.vsl.quality.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

@Service
public final class R2ClipArtifactStorage implements ClipArtifactStorage {

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    public R2ClipArtifactStorage(
            S3Client client,
            S3Presigner presigner,
            @Value("${r2.bucket-name}") String bucket) {
        this.client = Objects.requireNonNull(client);
        this.presigner = Objects.requireNonNull(presigner);
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalArgumentException("R2 bucket name is required");
        }
        this.bucket = bucket;
    }

    // EARS[FR-008, NFR-005]: Bound private landmark reads before loading into memory.
    @Override
    public Optional<byte[]> read(String key, int maximumBytes) {
        requireKey(key);
        if (maximumBytes <= 0) {
            throw new IllegalArgumentException("maximumBytes must be positive");
        }
        try {
            HeadObjectResponse head = client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket).key(key).build());
            if (head.contentLength() == null || head.contentLength() < 0
                    || head.contentLength() > maximumBytes) {
                throw new InvalidClipArtifactException("Clip artifact exceeds the allowed size");
            }
            try (ResponseInputStream<GetObjectResponse> response = client.getObject(
                    GetObjectRequest.builder().bucket(bucket).key(key).build())) {
                return Optional.of(readBounded(response, maximumBytes));
            }
        } catch (NoSuchKeyException exception) {
            return Optional.empty();
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return Optional.empty();
            }
            throw new QualityStorageException("Clip storage is unavailable", exception);
        } catch (SdkException exception) {
            throw new QualityStorageException("Clip storage is unavailable", exception);
        } catch (IOException exception) {
            throw new QualityStorageException("Clip storage is unavailable", exception);
        }
    }

    // EARS[FR-010, NFR-002]: Issue a short-lived URL without exposing R2 credentials or object keys.
    @Override
    public PresignedDownload presignGet(String key, Duration validity) {
        requireKey(key);
        if (validity == null || validity.isZero() || validity.isNegative()) {
            throw new IllegalArgumentException("validity must be positive");
        }
        try {
            GetObjectRequest objectRequest = GetObjectRequest.builder().bucket(bucket).key(key).build();
            String url = presigner.presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(validity).getObjectRequest(objectRequest).build())
                    .url().toString();
            return new PresignedDownload(url, Instant.now().plus(validity));
        } catch (S3Exception exception) {
            throw new QualityStorageException("Clip storage is unavailable", exception);
        } catch (SdkException exception) {
            throw new QualityStorageException("Clip storage is unavailable", exception);
        }
    }

    private static void requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("R2 object key is required");
        }
    }

    private static byte[] readBounded(ResponseInputStream<GetObjectResponse> response, int maximumBytes)
            throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(maximumBytes, 8192));
        byte[] buffer = new byte[8192];
        long total = 0;
        while (true) {
            long remainingProbe = (long) maximumBytes + 1L - total;
            if (remainingProbe <= 0) {
                throw new InvalidClipArtifactException("Clip artifact exceeds the allowed size");
            }
            int read = response.read(buffer, 0, (int) Math.min(buffer.length, remainingProbe));
            if (read < 0) {
                return output.toByteArray();
            }
            output.write(buffer, 0, read);
            total += read;
            if (total > maximumBytes) {
                throw new InvalidClipArtifactException("Clip artifact exceeds the allowed size");
            }
        }
    }
}
