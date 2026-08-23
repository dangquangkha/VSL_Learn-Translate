package com.vsl.vocabulary.controller;

import com.vsl.vocabulary.dto.VocabularyValidationRequest;
import com.vsl.vocabulary.dto.VocabularyValidationResponse;
import com.vsl.vocabulary.service.VocabularyMutationValidator;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/vocabulary")
public class AdminVocabularyController {

    private final VocabularyMutationValidator validator;

    public AdminVocabularyController(VocabularyMutationValidator validator) {
        this.validator = validator;
    }

    // EARS[FR-016, FR-019, FR-028]: ADMIN-only preflight for future atomic P4 vocabulary mutations.
    @PostMapping("/validate")
    public VocabularyValidationResponse validate(
            @RequestBody(required = false) VocabularyValidationRequest request) {
        return validator.validate(request);
    }
}
