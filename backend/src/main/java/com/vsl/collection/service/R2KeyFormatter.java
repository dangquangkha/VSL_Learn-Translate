package com.vsl.collection.service;

import java.util.UUID;
import java.util.regex.Pattern;

// EARS[FR-003]: R2 Object Key Formatter
public class R2KeyFormatter {

    private static final Pattern SAFE_SEGMENT = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    public static String formatUploadKey(String participantCode, String target, String clipId) {
        String id = (clipId != null && !clipId.isBlank()) ? clipId : UUID.randomUUID().toString();
        if ("LANDMARK".equalsIgnoreCase(target)) {
            return String.format("landmarks/%s/%s.bin", participantCode, id);
        }
        return String.format("clips/%s/%s.webm", participantCode, id);
    }

    public static String formatReferenceSignKey(Long signId) {
        return String.format("reference/signs/sign_%d.mp4", signId);
    }

    public static String formatReferencePhraseKey(Long phraseId) {
        return String.format("reference/phrases/phrase_%d.mp4", phraseId);
    }

    public static boolean isOwnedUploadKey(String participantCode, String target, String key) {
        if (participantCode == null || !SAFE_SEGMENT.matcher(participantCode).matches()
                || target == null || key == null || key.isBlank()) {
            return false;
        }
        boolean landmark = "LANDMARK".equalsIgnoreCase(target);
        boolean video = "VIDEO".equalsIgnoreCase(target);
        if (!landmark && !video) {
            return false;
        }
        String prefix = (landmark ? "landmarks/" : "clips/") + participantCode + "/";
        String suffix = landmark ? ".bin" : ".webm";
        if (!key.startsWith(prefix) || !key.endsWith(suffix)) {
            return false;
        }
        String objectId = key.substring(prefix.length(), key.length() - suffix.length());
        return SAFE_SEGMENT.matcher(objectId).matches();
    }
}
