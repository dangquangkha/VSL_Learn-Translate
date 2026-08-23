package com.vsl.vocabulary.dto;

import java.util.List;

public record VocabularyValidationResponse(
        boolean valid,
        String mutationType,
        String dictionarySource,
        List<Long> signIds,
        List<Long> signIdSequence,
        String verifiedBy
) {
}
