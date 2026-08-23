package com.vsl.collection.dto;

import java.util.Map;
import java.util.UUID;

public class UploadUrlResponse {
    private UUID uploadId;
    private String uploadUrl;
    private String r2Key;
    private long expiresInSeconds;
    private Map<String, String> requiredHeaders;

    public UploadUrlResponse() {}
    public UploadUrlResponse(String uploadUrl, String r2Key, long expiresInSeconds) {
        this.uploadUrl = uploadUrl;
        this.r2Key = r2Key;
        this.expiresInSeconds = expiresInSeconds;
    }

    public UploadUrlResponse(
            UUID uploadId,
            String uploadUrl,
            String r2Key,
            long expiresInSeconds,
            Map<String, String> requiredHeaders) {
        this.uploadId = uploadId;
        this.uploadUrl = uploadUrl;
        this.r2Key = r2Key;
        this.expiresInSeconds = expiresInSeconds;
        this.requiredHeaders = Map.copyOf(requiredHeaders);
    }

    public UUID getUploadId() { return uploadId; }
    public void setUploadId(UUID uploadId) { this.uploadId = uploadId; }

    public String getUploadUrl() { return uploadUrl; }
    public void setUploadUrl(String uploadUrl) { this.uploadUrl = uploadUrl; }

    public String getR2Key() { return r2Key; }
    public void setR2Key(String r2Key) { this.r2Key = r2Key; }

    public long getExpiresInSeconds() { return expiresInSeconds; }
    public void setExpiresInSeconds(long expiresInSeconds) { this.expiresInSeconds = expiresInSeconds; }
    public Map<String, String> getRequiredHeaders() { return requiredHeaders; }
    public void setRequiredHeaders(Map<String, String> requiredHeaders) {
        this.requiredHeaders = requiredHeaders == null ? null : Map.copyOf(requiredHeaders);
    }
}
