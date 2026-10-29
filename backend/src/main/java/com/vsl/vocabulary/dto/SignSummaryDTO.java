package com.vsl.vocabulary.dto;

public record SignSummaryDTO(
    String code,
    int labelIndex,
    String displayNameVi,
    boolean hasReferenceClip,
    String dictionarySource
) {}
