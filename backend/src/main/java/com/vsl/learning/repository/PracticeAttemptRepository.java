package com.vsl.learning.repository;

import com.vsl.learning.entity.PracticeAttempt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface PracticeAttemptRepository extends JpaRepository<PracticeAttempt, Long> {

    List<PracticeAttempt> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    // Tất cả thời điểm luyện của một người dùng — dùng để tính streakDays (FR-008-22).
    // Lấy toàn bộ chứ không giới hạn trang: chuỗi ngày liên tiếp có thể dài hơn danh sách
    // "lượt gần đây" hiển thị trên màn tiến độ.
    @Query("select a.createdAt from PracticeAttempt a where a.userId = :userId")
    List<Instant> findAllCreatedAtByUserId(@Param("userId") Long userId);
}
