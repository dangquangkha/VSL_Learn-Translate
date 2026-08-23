package com.vsl.collection.service;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

// EARS[FR-008, NFR-002]: Anonymous participants authorize direct uploads with an unguessable capability.
@Service
public class ParticipantCapabilityService {

    private static final int TOKEN_BYTES = 32;
    private final SecureRandom random = new SecureRandom();

    public IssuedCapability issue() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new IssuedCapability(token, sha256(token));
    }

    public boolean matches(String token, String expectedHash) {
        if (token == null || token.isBlank()
                || expectedHash == null || !expectedHash.matches("[0-9a-f]{64}")) {
            return false;
        }
        return MessageDigest.isEqual(
                sha256(token).getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public record IssuedCapability(String token, String hash) {
    }
}
