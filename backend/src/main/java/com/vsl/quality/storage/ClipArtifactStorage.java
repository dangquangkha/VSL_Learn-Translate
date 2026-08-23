package com.vsl.quality.storage;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public interface ClipArtifactStorage {

    Optional<byte[]> read(String key, int maximumBytes);

    PresignedDownload presignGet(String key, Duration validity);

    record PresignedDownload(String url, Instant expiresAt) {
    }
}
