package com.vsl.quality;

import com.vsl.auth.exception.GlobalExceptionHandler;
import com.vsl.auth.security.JwtAuthenticationFilter;
import com.vsl.auth.security.JwtTokenProvider;
import com.vsl.auth.security.RestAccessDeniedHandler;
import com.vsl.auth.security.RestAuthenticationEntryPoint;
import com.vsl.auth.security.SecurityConfig;
import com.vsl.common.api.ApiException;
import com.vsl.common.api.CorrelationIdFilter;
import com.vsl.quality.controller.AdminQualityController;
import com.vsl.quality.service.AdminQualityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminQualityController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        CorrelationIdFilter.class, GlobalExceptionHandler.class})
class AdminQualityWebSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminQualityService service;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void anonymousReviewQueueRequestReturnsStable401() throws Exception {
        mockMvc.perform(get("/api/admin/clips"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId", matchesPattern(
                        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    @Test
    @WithMockUser(authorities = "LEARNER")
    void learnerCannotReadReviewQueue() throws Exception {
        mockMvc.perform(get("/api/admin/clips"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void adminCanReadPaginatedReviewQueue() throws Exception {
        when(service.list(any(), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/api/admin/clips")
                        .param("status", "NEEDS_REVIEW")
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin@example.com", authorities = "ADMIN")
    void invalidReviewTransitionUsesStableErrorContract() throws Exception {
        when(service.review(101L, "ACCEPTED", null, "admin@example.com"))
                .thenThrow(new ApiException(HttpStatus.CONFLICT,
                        "INVALID_QUALITY_TRANSITION", "Clip is not awaiting review"));

        mockMvc.perform(patch("/api/admin/clips/101")
                        .contentType("application/json")
                        .content("{\"decision\":\"ACCEPTED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_QUALITY_TRANSITION"));
    }

    @Test
    @WithMockUser(username = "admin@example.com", authorities = "ADMIN")
    void nullReviewBodyReturnsStable400InsteadOfNullPointer500() throws Exception {
        mockMvc.perform(patch("/api/admin/clips/101")
                        .contentType("application/json")
                        .content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
