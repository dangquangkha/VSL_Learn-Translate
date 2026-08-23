package com.vsl.vocabulary.service;

import com.vsl.common.api.ApiException;
import com.vsl.participant.ParticipantDirectory;
import com.vsl.participant.ParticipantDirectory.ParticipantProfile;
import com.vsl.quality.service.SignDirectory;
import com.vsl.vocabulary.dto.VocabularyValidationRequest;
import com.vsl.vocabulary.dto.VocabularyValidationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class VocabularyMutationValidator {

    private static final Set<String> MUTATION_TYPES = Set.of(
            "SIGN", "PHRASE", "PHRASE_SIGNS", "PHRASE_ORDER");
    private static final Pattern QIPEDC_SOURCE = Pattern.compile(
            "^QIPEDC(?:\\s*:\\s*(\\S(?:.*\\S)?))?$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final SignDirectory signs;
    private final ParticipantDirectory participants;

    public VocabularyMutationValidator(SignDirectory signs, ParticipantDirectory participants) {
        this.signs = Objects.requireNonNull(signs);
        this.participants = Objects.requireNonNull(participants);
    }

    // EARS[FR-016, FR-028]: Validate provenance and references before a future P4 transaction mutates vocabulary.
    public VocabularyValidationResponse validate(VocabularyValidationRequest request) {
        if (request == null) {
            throw sourceError("Vocabulary validation request is required");
        }

        String mutationType = normalizeType(request.mutationType());
        String dictionarySource = normalizeDictionarySource(request.dictionarySource());

        List<Long> signIds = normalizeIds(request.signIds(), mutationType);
        List<Long> signIdSequence = normalizeIds(request.signIdSequence(), mutationType);
        String verifiedBy = trimToNull(request.verifiedBy());

        if ("PHRASE_SIGNS".equals(mutationType) && signIds.isEmpty()) {
            throw sourceError("PHRASE_SIGNS requires at least one signId");
        }
        if ("PHRASE".equals(mutationType) && verifiedBy == null) {
            throw sourceError("PHRASE requires verifiedBy from a registered VSL-fluent participant");
        }
        if ("PHRASE_ORDER".equals(mutationType)
                && (signIdSequence.isEmpty() || verifiedBy == null)) {
            throw phraseOrderError("PHRASE_ORDER requires signIdSequence and verifiedBy", Map.of());
        }

        List<Long> referencedSignIds = new ArrayList<>(signIds.size() + signIdSequence.size());
        referencedSignIds.addAll(signIds);
        referencedSignIds.addAll(signIdSequence);
        List<Long> missingSignIds = new LinkedHashSet<>(referencedSignIds).stream()
                .filter(signId -> !signs.exists(signId))
                .toList();
        if (!missingSignIds.isEmpty()) {
            Map<String, Object> details = Map.of("missingSignIds", missingSignIds);
            if ("PHRASE_ORDER".equals(mutationType)) {
                throw phraseOrderError("Phrase order references unknown signs", details);
            }
            throw sourceError("Vocabulary mutation references unknown signs", details);
        }
        if (Set.of("PHRASE", "PHRASE_ORDER").contains(mutationType)) {
            Map<String, ParticipantProfile> profiles;
            try {
                profiles = participants.findByCodes(Set.of(verifiedBy));
            } catch (RuntimeException exception) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "VOCABULARY_PROVENANCE_UNAVAILABLE",
                        "Vocabulary provenance registry is temporarily unavailable");
            }
            ParticipantProfile verifier = profiles == null ? null : profiles.get(verifiedBy);
            if (verifier == null || !verifier.knowsVsl()) {
                Map<String, Object> details = Map.of("verifiedBy", verifiedBy);
                if ("PHRASE_ORDER".equals(mutationType)) {
                    throw phraseOrderError("verifiedBy must reference a registered VSL-fluent participant",
                            details);
                }
                throw sourceError("verifiedBy must reference a registered VSL-fluent participant", details);
            }
        }

        return new VocabularyValidationResponse(
                true, mutationType, dictionarySource, signIds, signIdSequence, verifiedBy);
    }

    private static String normalizeDictionarySource(String value) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            throw sourceError("dictionarySource is required");
        }
        Matcher matcher = QIPEDC_SOURCE.matcher(normalized);
        if (!matcher.matches()) {
            throw sourceError("dictionarySource must reference the approved QIPEDC authority");
        }
        String reference = trimToNull(matcher.group(1));
        return reference == null ? "QIPEDC" : "QIPEDC: " + reference;
    }

    private static String normalizeType(String value) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            throw sourceError("mutationType is required");
        }
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!MUTATION_TYPES.contains(normalized)) {
            throw sourceError("mutationType must be SIGN, PHRASE, PHRASE_SIGNS or PHRASE_ORDER",
                    Map.of("mutationType", normalized));
        }
        return normalized;
    }

    private static List<Long> normalizeIds(List<Long> values, String mutationType) {
        if (values == null) {
            return List.of();
        }
        List<Long> invalid = values.stream()
                .filter(value -> value == null || value <= 0)
                .toList();
        if (!invalid.isEmpty()) {
            Map<String, Object> details = Map.of("invalidSignIds", invalid);
            if ("PHRASE_ORDER".equals(mutationType)) {
                throw phraseOrderError("Phrase order contains invalid sign ids", details);
            }
            throw sourceError("Vocabulary mutation contains invalid sign ids", details);
        }
        return List.copyOf(values);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private static ApiException sourceError(String message) {
        return sourceError(message, Map.of());
    }

    private static ApiException sourceError(String message, Map<String, ?> details) {
        return new ApiException(HttpStatus.BAD_REQUEST,
                "INVALID_VOCABULARY_SOURCE", message, details);
    }

    private static ApiException phraseOrderError(String message, Map<String, ?> details) {
        return new ApiException(HttpStatus.BAD_REQUEST,
                "INVALID_PHRASE_ORDER", message, details);
    }
}
