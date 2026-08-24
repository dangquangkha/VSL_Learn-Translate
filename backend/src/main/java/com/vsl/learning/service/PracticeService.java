package com.vsl.learning.service;

import com.vsl.common.api.ApiException;
import com.vsl.learning.dto.PracticeAttemptRequest;
import com.vsl.learning.dto.PracticeAttemptResponse;
import com.vsl.learning.entity.PracticeAttempt;
import com.vsl.vocabulary.entity.Sign;
import com.vsl.learning.entity.UserSignProgress;
import com.vsl.learning.entity.UserSignProgressId;
import com.vsl.learning.entity.Verdict;
import com.vsl.learning.repository.PracticeAttemptRepository;
import com.vsl.learning.repository.SignLookupRepository;
import com.vsl.learning.repository.UserSignProgressRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

// EARS[FR-008-16, FR-008-18..20, FR-008-28..31, spec §5.4]: ghi một lượt luyện tập và cập
// nhật bậc Leitner. Danh tính người học PHẢI truyền vào bằng tham số `userId` lấy từ
// SecurityContext ở tầng controller — service này không đọc `userId` từ bất kỳ đâu khác,
// và PracticeAttemptRequest cố tình không có trường đó (FR-008-29).
@Service
public class PracticeService {

    private final PracticeAttemptRepository attempts;
    private final UserSignProgressRepository progress;
    private final SignLookupRepository signs;
    private final Clock clock;

    public PracticeService(PracticeAttemptRepository attempts, UserSignProgressRepository progress,
                            SignLookupRepository signs, Clock clock) {
        this.attempts = attempts;
        this.progress = progress;
        this.signs = signs;
        this.clock = clock;
    }

    @Transactional
    public PracticeAttemptResponse recordAttempt(Long userId, PracticeAttemptRequest request) {
        int score = request.score();
        if (score < 0 || score > 100) {
            // FR-008-28: score ngoài 0..100 -> 400, không chạm tới repository nào.
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCORE",
                    "score phải nằm trong khoảng 0..100", Map.of("score", score));
        }

        Sign sign = signs.findByCode(request.signCode())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SIGN_NOT_FOUND",
                        "Không tìm thấy ký hiệu '" + request.signCode() + "'"));

        // FR-008-31: verdict luôn tự tính từ score, không tin verdict client gửi (request DTO
        // còn không có trường đó).
        Verdict verdict = LeitnerScheduler.verdictFor(score);
        Instant now = clock.instant();

        PracticeAttempt attempt = new PracticeAttempt(userId, sign.getId(), score, verdict,
                request.predictedLabel(), (float) request.confidence(), now);
        attempts.save(attempt);

        UserSignProgressId progressId = new UserSignProgressId(userId, sign.getId());
        UserSignProgress record = progress.findById(progressId)
                .orElseGet(() -> UserSignProgress.starting(userId, sign.getId(), now));

        int nextBox = LeitnerScheduler.nextBox(record.getLeitnerBox(), verdict);
        Instant dueAt = LeitnerScheduler.dueAt(now, nextBox);
        record.applyAttempt(nextBox, dueAt, score, verdict == Verdict.PASS, now);
        progress.save(record);

        return new PracticeAttemptResponse(score, verdict, nextBox, dueAt);
    }
}
