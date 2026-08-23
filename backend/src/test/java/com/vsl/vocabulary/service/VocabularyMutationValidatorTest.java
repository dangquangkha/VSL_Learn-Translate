package com.vsl.vocabulary.service;

import com.vsl.common.api.ApiException;
import com.vsl.participant.ParticipantDirectory;
import com.vsl.participant.ParticipantDirectory.ParticipantProfile;
import com.vsl.quality.service.SignDirectory;
import com.vsl.vocabulary.dto.VocabularyValidationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VocabularyMutationValidatorTest {

    @Mock
    private SignDirectory signs;
    @Mock
    private ParticipantDirectory participants;

    private VocabularyMutationValidator validator;

    @BeforeEach
    void setUp() {
        validator = new VocabularyMutationValidator(signs, participants);
    }

    @Test
    void validatesAndNormalizesAReferencedPhraseOrder() {
        when(signs.exists(7L)).thenReturn(true);
        when(signs.exists(8L)).thenReturn(true);
        when(participants.findByCodes(Set.of("fluent-vsl-01"))).thenReturn(Map.of(
                "fluent-vsl-01", new ParticipantProfile(
                        "fluent-vsl-01", false, true, false, true,
                        "SOUTH", "RIGHT", "25-34")));

        var result = validator.validate(new VocabularyValidationRequest(
                " phrase_order ", " QIPEDC: xin-chao ", List.of(),
                List.of(7L, 8L), " fluent-vsl-01 "));

        assertThat(result.valid()).isTrue();
        assertThat(result.mutationType()).isEqualTo("PHRASE_ORDER");
        assertThat(result.dictionarySource()).isEqualTo("QIPEDC: xin-chao");
        assertThat(result.signIdSequence()).containsExactly(7L, 8L);
        assertThat(result.verifiedBy()).isEqualTo("fluent-vsl-01");
    }

    @Test
    void rejectsBlankDictionarySourceBeforeLookingUpReferences() {
        var request = new VocabularyValidationRequest(
                "SIGN", "  ", List.of(), List.of(), null);

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(400);
                    assertThat(error.code()).isEqualTo("INVALID_VOCABULARY_SOURCE");
                });
        verifyNoInteractions(signs);
    }

    @Test
    void rejectsUnapprovedDictionarySourceInsteadOfTreatingAnyTextAsVerified() {
        var request = new VocabularyValidationRequest(
                "SIGN", "UNVERIFIED", List.of(), List.of(), null);

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(400);
                    assertThat(error.code()).isEqualTo("INVALID_VOCABULARY_SOURCE");
                });
        verifyNoInteractions(signs);
    }

    @Test
    void rejectsUnknownSignReferenceWithoutPartialValidationSuccess() {
        when(signs.exists(7L)).thenReturn(true);
        when(signs.exists(99L)).thenReturn(false);
        var request = new VocabularyValidationRequest(
                "PHRASE_SIGNS", "QIPEDC: giao-tiep", List.of(7L, 99L), List.of(), null);

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo("INVALID_VOCABULARY_SOURCE");
                    assertThat(error.details()).containsEntry("missingSignIds", List.of(99L));
                });
    }

    @Test
    void requiresVerifiedByAndSequenceForPhraseOrder() {
        var missingVerifier = new VocabularyValidationRequest(
                "PHRASE_ORDER", "QIPEDC: cam-on", List.of(), List.of(7L), " ");
        var missingSequence = new VocabularyValidationRequest(
                "PHRASE_ORDER", "QIPEDC: cam-on", List.of(), List.of(), "fluent-vsl-01");

        assertThatThrownBy(() -> validator.validate(missingVerifier))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_PHRASE_ORDER"));
        assertThatThrownBy(() -> validator.validate(missingSequence))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_PHRASE_ORDER"));
    }

    @Test
    void rejectsPhraseOrderVerifierThatIsNotInTheParticipantRegistry() {
        when(signs.exists(7L)).thenReturn(true);
        var request = new VocabularyValidationRequest(
                "PHRASE_ORDER", "QIPEDC: cam-on", List.of(), List.of(7L), "unknown-verifier");

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(400);
                    assertThat(error.code()).isEqualTo("INVALID_PHRASE_ORDER");
                });
    }

    @Test
    void rejectsRegisteredParticipantWhoIsNotVslFluentAsPhraseOrderVerifier() {
        when(signs.exists(7L)).thenReturn(true);
        when(participants.findByCodes(Set.of("NOVICE-01"))).thenReturn(Map.of(
                "NOVICE-01", new ParticipantProfile(
                        "NOVICE-01", false, false, false, true,
                        "SOUTH", "RIGHT", "18-24")));
        var request = new VocabularyValidationRequest(
                "PHRASE_ORDER", "QIPEDC: cam-on", List.of(), List.of(7L), "NOVICE-01");

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_PHRASE_ORDER"));
    }

    @Test
    void requiresARegisteredFluentVerifierForPhraseContent() {
        var request = new VocabularyValidationRequest(
                "PHRASE", "QIPEDC: xin-chao", List.of(), List.of(), null);

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo("INVALID_VOCABULARY_SOURCE"));
    }

    @Test
    void verifierRegistryFailureReturnsStable503AndNeverApprovesContent() {
        when(signs.exists(7L)).thenReturn(true);
        when(participants.findByCodes(Set.of("fluent-vsl-01")))
                .thenThrow(new DataAccessResourceFailureException("participants unavailable"));
        var request = new VocabularyValidationRequest(
                "PHRASE_ORDER", "QIPEDC: cam-on", List.of(), List.of(7L), "fluent-vsl-01");

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status().value()).isEqualTo(503);
                    assertThat(error.code()).isEqualTo("VOCABULARY_PROVENANCE_UNAVAILABLE");
                });
    }

    @Test
    void usesPhraseOrderErrorWhenItsSequenceReferencesAMissingSign() {
        when(signs.exists(7L)).thenReturn(true);
        when(signs.exists(99L)).thenReturn(false);
        var request = new VocabularyValidationRequest(
                "PHRASE_ORDER", "QIPEDC: cam-on", List.of(), List.of(7L, 99L), "fluent-vsl-01");

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo("INVALID_PHRASE_ORDER");
                    assertThat(error.details()).containsEntry("missingSignIds", List.of(99L));
                });
    }
}
