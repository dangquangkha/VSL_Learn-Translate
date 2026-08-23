package com.vsl.quality.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vsl.collection.entity.Clip;

public record QualityEvaluation(Clip.QualityStatus decision, ObjectNode metrics) {
}
