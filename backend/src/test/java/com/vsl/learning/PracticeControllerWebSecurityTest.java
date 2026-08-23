package com.vsl.learning;

import com.vsl.auth.exception.GlobalExceptionHandler;
import com.vsl.auth.security.JwtAuthenticationFilter;
import com.vsl.auth.security.JwtTokenProvider;
import com.vsl.auth.security.RestAccessDeniedHandler;
import com.vsl.auth.security.RestAuthenticationEntryPoint;
import com.vsl.auth.security.SecurityConfig;
import com.vsl.common.api.ApiException;
import com.vsl.common.api.CorrelationIdFilter;
import com.vsl.learning.controller.PracticeController;
import com.vsl.learning.dto.PracticeAttemptResponse;
import com.vsl.learning.entity.Verdict;
import com.vsl.learning.service.PracticeService;
import com.vsl.learning.service.ProgressService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Lấy ModelRegistryWebSecurityTest làm mẫu: import đúng bộ hạ tầng bảo mật thật (SecurityConfig
// KHÔNG bị mock) và chỉ @MockBean các service tầng dưới, để kiểm chứng đúng hành vi 401/403/400
// mà /api/practice/** trả về — không phải hành vi nghiệp vụ (đã có PracticeServiceTest/
// ProgressServiceTest phủ riêng).
@WebMvcTest(controllers = PracticeController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        CorrelationIdFilter.class, GlobalExceptionHandler.class})
class PracticeControllerWebSecurityTest {

    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PracticeService practiceService;
    @MockBean
    private ProgressService progressService;
    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    // Mô phỏng đúng những gì JwtAuthenticationFilter thật sẽ đặt vào SecurityContext: principal
    // là userId kiểu Long lấy từ JWT (xem JwtAuthenticationFilter.java), không phải username.
    private static Authentication learner(Long userId) {
        return new UsernamePasswordAuthenticationToken(userId, null,
                List.of(new SimpleGrantedAuthority("LEARNER")));
    }

    @Test
    void chuaDangNhapGoiPostAttemptsTra401DungKhuonApiErrorResponse() throws Exception {
        mockMvc.perform(post("/api/practice/attempts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signCode\":\"chao\",\"score\":80,\"predictedLabel\":\"chao\",\"confidence\":0.8}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId", matchesPattern(UUID_PATTERN)))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    @Test
    void chuaDangNhapGoiGetProgressTra401() throws Exception {
        mockMvc.perform(get("/api/practice/progress"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void vaiTroKhongPhaiLearnerHoacAdminTra403() throws Exception {
        mockMvc.perform(get("/api/practice/progress")
                        .with(authentication(new UsernamePasswordAuthenticationToken(42L, null,
                                List.of(new SimpleGrantedAuthority("CONTRIBUTOR"))))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void scoreNgoaiKhoang0Den100Tra400DungKhuonApiErrorResponse() throws Exception {
        // FR-008-28: validate thật nằm ở PracticeService (đã phủ ở PracticeServiceTest). Test
        // web-layer này chỉ xác nhận ApiException 400 mà service ném ra được GlobalExceptionHandler
        // dịch đúng thành JSON {code, message, correlationId, details} với status 400.
        when(practiceService.recordAttempt(any(), any())).thenThrow(new ApiException(
                HttpStatus.BAD_REQUEST, "INVALID_SCORE", "score phải nằm trong khoảng 0..100"));

        mockMvc.perform(post("/api/practice/attempts")
                        .with(authentication(learner(42L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signCode\":\"chao\",\"score\":150,\"predictedLabel\":\"chao\",\"confidence\":0.9}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SCORE"))
                .andExpect(jsonPath("$.correlationId", matchesPattern(UUID_PATTERN)))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    @Test
    void signCodeKhongTonTaiTra404() throws Exception {
        when(practiceService.recordAttempt(any(), any())).thenThrow(new ApiException(
                HttpStatus.NOT_FOUND, "SIGN_NOT_FOUND", "Không tìm thấy ký hiệu 'xyz'"));

        mockMvc.perform(post("/api/practice/attempts")
                        .with(authentication(learner(42L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signCode\":\"xyz\",\"score\":80,\"predictedLabel\":\"xyz\",\"confidence\":0.8}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SIGN_NOT_FOUND"));
    }

    @Test
    void luyenTapHopLeTra201VoiDungThanPhanHoi() throws Exception {
        when(practiceService.recordAttempt(eq(42L), any())).thenReturn(
                new PracticeAttemptResponse(82, Verdict.PASS, 3, Instant.parse("2026-08-26T10:00:00Z")));

        mockMvc.perform(post("/api/practice/attempts")
                        .with(authentication(learner(42L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signCode\":\"chao\",\"score\":82,\"predictedLabel\":\"chao\",\"confidence\":0.82}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(82))
                .andExpect(jsonPath("$.verdict").value("PASS"))
                .andExpect(jsonPath("$.leitnerBox").value(3))
                .andExpect(jsonPath("$.dueAt").value("2026-08-26T10:00:00Z"));
    }

    @Test
    void userIdTrongBodyBiBoQuaDanhTinhLayTuJwt() throws Exception {
        // AC-08: body cố ý nhét userId=999 khác hẳn userId=42 trong JWT giả lập — controller
        // phải gọi service với đúng 42L (danh tính từ SecurityContext), 999 chỉ là nhiễu.
        when(practiceService.recordAttempt(eq(42L), any())).thenReturn(
                new PracticeAttemptResponse(80, Verdict.PASS, 2, Instant.parse("2026-08-25T00:00:00Z")));

        mockMvc.perform(post("/api/practice/attempts")
                        .with(authentication(learner(42L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":999,\"signCode\":\"chao\",\"score\":80,\"predictedLabel\":\"chao\",\"confidence\":0.8}"))
                .andExpect(status().isCreated());

        verify(practiceService).recordAttempt(eq(42L), any());
    }
}
