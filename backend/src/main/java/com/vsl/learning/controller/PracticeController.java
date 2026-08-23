package com.vsl.learning.controller;

import com.vsl.learning.dto.PracticeAttemptRequest;
import com.vsl.learning.dto.PracticeAttemptResponse;
import com.vsl.learning.dto.ProgressResponse;
import com.vsl.learning.service.PracticeService;
import com.vsl.learning.service.ProgressService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// EARS[FR-008-16, FR-008-21, FR-008-29, FR-008-32, spec §5.4]: `/api/practice/**` — quyền
// truy cập (401/403) đã khai báo sẵn ở SecurityConfig (`hasAnyAuthority("LEARNER", "ADMIN")`),
// controller này KHÔNG kiểm tra lại. Danh tính người học LUÔN lấy từ Authentication do
// JwtAuthenticationFilter đặt vào SecurityContext (principal = userId kiểu Long) — không bao
// giờ từ request body (FR-008-29, AC-08).
@RestController
@RequestMapping("/api/practice")
public class PracticeController {

    private final PracticeService practiceService;
    private final ProgressService progressService;

    public PracticeController(PracticeService practiceService, ProgressService progressService) {
        this.practiceService = practiceService;
        this.progressService = progressService;
    }

    @PostMapping("/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    public PracticeAttemptResponse recordAttempt(@RequestBody PracticeAttemptRequest request,
                                                  Authentication authentication) {
        return practiceService.recordAttempt(currentUserId(authentication), request);
    }

    @GetMapping("/progress")
    public ProgressResponse progress(Authentication authentication) {
        return progressService.getProgress(currentUserId(authentication));
    }

    // JwtAuthenticationFilter đặt userId (Long) làm principal thẳng (xem
    // com.vsl.auth.security.JwtAuthenticationFilter). Nhánh getName() chỉ là lưới an toàn cho
    // các cách xác thực khác còn hợp lệ về mặt Spring Security nhưng không đặt principal kiểu
    // Long trực tiếp.
    private static Long currentUserId(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long userId) {
            return userId;
        }
        return Long.valueOf(authentication.getName());
    }
}
