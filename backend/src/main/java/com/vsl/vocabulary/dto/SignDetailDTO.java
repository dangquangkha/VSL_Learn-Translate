package com.vsl.vocabulary.dto;

public record SignDetailDTO(
    String code,
    int labelIndex,
    String displayNameVi,
    String topic,
    String descriptionVi,
    String referenceClipPath,
    String dictionarySource
) {}
