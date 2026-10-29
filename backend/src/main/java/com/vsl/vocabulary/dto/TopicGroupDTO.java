package com.vsl.vocabulary.dto;

import java.util.List;

public record TopicGroupDTO(
    String topic,
    List<SignSummaryDTO> signs
) {}
