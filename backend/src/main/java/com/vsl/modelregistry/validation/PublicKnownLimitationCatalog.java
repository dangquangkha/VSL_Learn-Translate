package com.vsl.modelregistry.validation;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps reviewed limitation codes to fixed public text so model-upload metadata cannot publish free text.
 */
public final class PublicKnownLimitationCatalog {

    private static final Map<String, String> PUBLIC_TEXT_BY_CODE = Map.of(
            "ISOLATED_SIGNS_ONLY",
            "Chỉ hỗ trợ nhận dạng ký hiệu đơn lẻ, chưa hỗ trợ câu VSL liên tục.",
            "LIMITED_REGIONAL_COVERAGE",
            "Dữ liệu chưa đại diện đầy đủ cho các biến thể vùng miền.",
            "NOVICE_SIGNER_DATA_ONLY",
            "Số liệu hiện chỉ đại diện cho người mới học VSL.",
            "TEST_B_NOT_AVAILABLE",
            "Chưa có kết quả Test B từ người sử dụng VSL thành thạo.");

    private PublicKnownLimitationCatalog() {
    }

    public static boolean isSupportedCode(String code) {
        return PUBLIC_TEXT_BY_CODE.containsKey(code);
    }

    public static Set<String> supportedCodes() {
        return PUBLIC_TEXT_BY_CODE.keySet();
    }

    public static List<String> publicTexts(JsonNode codesNode) {
        if (codesNode == null || !codesNode.isArray() || codesNode.isEmpty()) {
            throw new IllegalArgumentException("knownLimitations must be a non-empty code array");
        }
        Set<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();
        for (JsonNode codeNode : codesNode) {
            if (!codeNode.isTextual()) {
                throw new IllegalArgumentException("knownLimitations must contain only reviewed codes");
            }
            String code = codeNode.asText();
            String publicText = PUBLIC_TEXT_BY_CODE.get(code);
            if (publicText == null || !seen.add(code)) {
                throw new IllegalArgumentException("knownLimitations contains an unknown or duplicate code");
            }
            result.add(publicText);
        }
        return List.copyOf(result);
    }
}
