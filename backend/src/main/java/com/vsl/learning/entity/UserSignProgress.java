package com.vsl.learning.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

// EARS[FR-008-18..20, spec §5.3]: bậc Leitner hiện tại của một cặp (người học, ký hiệu).
// Một dòng được tạo mới ở bậc 1 khi người học luyện ký hiệu đó lần đầu; PracticeService áp
// dụng LeitnerScheduler.nextBox()/dueAt() đồng nhất cho cả dòng mới lẫn dòng đã có.
@Entity
@Table(name = "user_sign_progress")
@IdClass(UserSignProgressId.class)
public class UserSignProgress {

    private static final short STARTING_BOX = 1;

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Id
    @Column(name = "sign_id")
    private Long signId;

    @Column(name = "leitner_box", nullable = false)
    private short leitnerBox;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "last_score", nullable = false)
    private short lastScore;

    @Column(name = "total_attempts", nullable = false)
    private int totalAttempts;

    @Column(name = "passed_attempts", nullable = false)
    private int passedAttempts;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserSignProgress() {
    }

    private UserSignProgress(Long userId, Long signId, short leitnerBox, Instant dueAt,
                              short lastScore, int totalAttempts, int passedAttempts, Instant updatedAt) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.signId = Objects.requireNonNull(signId, "signId");
        this.leitnerBox = leitnerBox;
        this.dueAt = Objects.requireNonNull(dueAt, "dueAt");
        this.lastScore = lastScore;
        this.totalAttempts = totalAttempts;
        this.passedAttempts = passedAttempts;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /** Dòng khởi tạo cho lần luyện đầu tiên của một cặp (người học, ký hiệu): bậc 1, chưa có lượt nào. */
    public static UserSignProgress starting(Long userId, Long signId, Instant now) {
        return new UserSignProgress(userId, signId, STARTING_BOX, now, (short) 0, 0, 0, now);
    }

    /** Ghi nhận kết quả bậc/tới hạn mới sau một lượt luyện — PracticeService đã tính sẵn nextBox/dueAt. */
    public void applyAttempt(int nextBox, Instant dueAt, int score, boolean passed, Instant now) {
        this.leitnerBox = (short) nextBox;
        this.dueAt = Objects.requireNonNull(dueAt, "dueAt");
        this.lastScore = (short) score;
        this.totalAttempts += 1;
        if (passed) {
            this.passedAttempts += 1;
        }
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public Long getUserId() {
        return userId;
    }

    public Long getSignId() {
        return signId;
    }

    public int getLeitnerBox() {
        return leitnerBox;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public int getLastScore() {
        return lastScore;
    }

    public int getTotalAttempts() {
        return totalAttempts;
    }

    public int getPassedAttempts() {
        return passedAttempts;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
