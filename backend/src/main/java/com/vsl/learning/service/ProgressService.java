package com.vsl.learning.service;

import com.vsl.learning.dto.ProgressResponse;
import com.vsl.learning.dto.RecentAttemptDTO;
import com.vsl.learning.dto.SignProgressDTO;
import com.vsl.learning.entity.PracticeAttempt;
import com.vsl.vocabulary.entity.Sign;
import com.vsl.learning.entity.UserSignProgress;
import com.vsl.learning.repository.PracticeAttemptRepository;
import com.vsl.learning.repository.SignLookupRepository;
import com.vsl.learning.repository.UserSignProgressRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

// EARS[FR-008-21, FR-008-22, spec §5.4]: dựng màn tiến độ — lịch sử điểm, chuỗi ngày luyện
// liên tiếp, danh sách ký hiệu tới hạn ôn.
@Service
public class ProgressService {

    // Múi giờ nghiệp vụ cho FR-008-22 — Việt Nam không có giờ mùa hè nên offset +07:00
    // không đổi quanh năm, tính ngày lịch trực tiếp từ Instant là đủ.
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    // Spec không nêu giới hạn cho "recentAttempts"; đây là một lựa chọn triển khai hợp lý để
    // tránh trả về toàn bộ lịch sử không giới hạn, không phải một con số spec đòi hỏi.
    private static final int RECENT_ATTEMPTS_LIMIT = 20;

    private final PracticeAttemptRepository attempts;
    private final UserSignProgressRepository progress;
    private final SignLookupRepository signs;
    private final Clock clock;

    public ProgressService(PracticeAttemptRepository attempts, UserSignProgressRepository progress,
                            SignLookupRepository signs, Clock clock) {
        this.attempts = attempts;
        this.progress = progress;
        this.signs = signs;
        this.clock = clock;
    }

    public ProgressResponse getProgress(Long userId) {
        Instant now = clock.instant();

        List<Instant> allTimestamps = attempts.findAllCreatedAtByUserId(userId);
        int streakDays = calculateStreakDays(allTimestamps, clock);

        List<UserSignProgress> progressRows = progress.findByUserId(userId);
        List<PracticeAttempt> recent = attempts.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(0, RECENT_ATTEMPTS_LIMIT));

        Set<Long> signIds = new LinkedHashSet<>();
        progressRows.forEach(row -> signIds.add(row.getSignId()));
        recent.forEach(attempt -> signIds.add(attempt.getSignId()));
        Map<Long, String> codeBySignId = signs.findAllById(signIds).stream()
                .collect(Collectors.toMap(Sign::getId, Sign::getCode));

        List<SignProgressDTO> perSign = progressRows.stream()
                .map(row -> new SignProgressDTO(
                        codeBySignId.get(row.getSignId()),
                        row.getLeitnerBox(),
                        row.getDueAt(),
                        row.getLastScore(),
                        row.getTotalAttempts(),
                        row.getPassedAttempts(),
                        !row.getDueAt().isAfter(now)))
                .toList();

        List<RecentAttemptDTO> recentAttempts = recent.stream()
                .map(attempt -> new RecentAttemptDTO(
                        codeBySignId.get(attempt.getSignId()),
                        attempt.getScore(),
                        attempt.getVerdict(),
                        attempt.getCreatedAt()))
                .toList();

        return new ProgressResponse(streakDays, perSign, recentAttempts);
    }

    /**
     * FR-008-22 — chuỗi ngày luyện liên tiếp, đọc nguyên văn quy tắc spec:
     * đếm lùi các ngày lịch (múi giờ Asia/Ho_Chi_Minh) liên tiếp có ít nhất một lượt luyện;
     * điểm bắt đầu là hôm nay nếu hôm nay đã có lượt, ngược lại là hôm qua; nếu cả hai đều
     * không có lượt thì trả 0; một ngày nhiều lượt vẫn chỉ tính một ngày.
     *
     * "Hôm nay" PHẢI đến từ tham số `clock`, không bao giờ gọi Instant.now() trực tiếp — đây
     * là điều kiện để test được AC-10a..AC-10d với ngày cố định.
     */
    public static int calculateStreakDays(List<Instant> attemptTimestamps, Clock clock) {
        Set<LocalDate> practiceDays = attemptTimestamps.stream()
                .map(toLocalDateInZone())
                .collect(Collectors.toSet());

        LocalDate today = LocalDate.now(clock.withZone(ZONE));
        LocalDate cursor;
        if (practiceDays.contains(today)) {
            cursor = today;
        } else if (practiceDays.contains(today.minusDays(1))) {
            cursor = today.minusDays(1);
        } else {
            return 0;
        }

        int streak = 0;
        while (practiceDays.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private static Function<Instant, LocalDate> toLocalDateInZone() {
        return instant -> LocalDateTime.ofInstant(instant, ZONE).toLocalDate();
    }
}
