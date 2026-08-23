package com.vsl.quality.storage;

public final class QualityStorageException extends RuntimeException {

    public QualityStorageException(String message) {
        super(message);
    }

    public QualityStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
