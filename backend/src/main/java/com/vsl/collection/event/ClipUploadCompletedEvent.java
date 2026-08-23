package com.vsl.collection.event;

public record ClipUploadCompletedEvent(Long clipId) {

    public ClipUploadCompletedEvent {
        if (clipId == null || clipId <= 0) {
            throw new IllegalArgumentException("clipId must be positive");
        }
    }
}
