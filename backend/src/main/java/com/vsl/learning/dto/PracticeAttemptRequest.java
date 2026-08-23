package com.vsl.learning.dto;

// EARS[FR-008-16, FR-008-29, spec §5.4]: request body của POST /api/practice/attempts.
// CỐ TÌNH không có trường `userId` hay `verdict`: danh tính luôn lấy từ JWT qua
// SecurityContext (FR-008-29), verdict luôn do backend tự tính từ `score` (FR-008-31). Nếu
// client vẫn gửi kèm hai trường đó trong JSON, Jackson bỏ qua vì DTO không khai báo chúng.
public record PracticeAttemptRequest(
        String signCode,
        int score,
        String predictedLabel,
        double confidence
) {
}
