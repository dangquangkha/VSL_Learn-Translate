package com.vsl.vocabulary;

import com.vsl.auth.exception.GlobalExceptionHandler;
import com.vsl.auth.security.JwtAuthenticationFilter;
import com.vsl.auth.security.JwtTokenProvider;
import com.vsl.auth.security.RestAccessDeniedHandler;
import com.vsl.auth.security.RestAuthenticationEntryPoint;
import com.vsl.auth.security.SecurityConfig;
import com.vsl.common.api.CorrelationIdFilter;
import com.vsl.participant.ParticipantDirectory;
import com.vsl.participant.ParticipantDirectory.ParticipantProfile;
import com.vsl.quality.service.SignDirectory;
import com.vsl.vocabulary.controller.AdminVocabularyController;
import com.vsl.vocabulary.service.VocabularyMutationValidator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminVocabularyController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        CorrelationIdFilter.class, GlobalExceptionHandler.class,
        VocabularyMutationValidator.class})
class AdminVocabularyWebSecurityTest {

    private static final String VALID_BODY = """
            {
              "mutationType": "PHRASE_ORDER",
              "dictionarySource": "QIPEDC: xin-chao",
              "signIds": [],
              "signIdSequence": [7, 8],
              "verifiedBy": "fluent-vsl-01"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VocabularyMutationValidator validator;

    @MockBean
    private SignDirectory signs;

    @MockBean
    private ParticipantDirectory participants;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void anonymousValidationRequestReturnsStable401() throws Exception {
        mockMvc.perform(post("/api/admin/vocabulary/validate")
                        .contentType("application/json")
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId", matchesPattern(
                        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    @Test
    @WithMockUser(authorities = "LEARNER")
    void learnerCannotValidateVocabularyMutation() throws Exception {
        mockMvc.perform(post("/api/admin/vocabulary/validate")
                        .contentType("application/json")
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void adminReceivesNormalizedValidationResult() throws Exception {
        when(signs.exists(7L)).thenReturn(true);
        when(signs.exists(8L)).thenReturn(true);
        when(participants.findByCodes(Set.of("fluent-vsl-01"))).thenReturn(Map.of(
                "fluent-vsl-01", new ParticipantProfile(
                        "fluent-vsl-01", false, true, false, true,
                        "SOUTH", "RIGHT", "25-34")));

        mockMvc.perform(post("/api/admin/vocabulary/validate")
                        .contentType("application/json")
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.mutationType").value("PHRASE_ORDER"))
                .andExpect(jsonPath("$.signIdSequence[1]").value(8));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void invalidSourceUsesStable400Contract() throws Exception {
        mockMvc.perform(post("/api/admin/vocabulary/validate")
                        .contentType("application/json")
                        .content(VALID_BODY.replace("QIPEDC: xin-chao", "  ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_VOCABULARY_SOURCE"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void nullBodyUsesVocabularyErrorInsteadOfNullPointer500() throws Exception {
        mockMvc.perform(post("/api/admin/vocabulary/validate")
                        .contentType("application/json")
                        .content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_VOCABULARY_SOURCE"));
    }
}
