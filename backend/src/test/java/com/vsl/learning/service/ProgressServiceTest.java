package com.vsl.learning.service;

import com.vsl.learning.dto.ProgressResponse;
import com.vsl.learning.entity.PracticeAttempt;
import com.vsl.vocabulary.entity.Sign;
import com.vsl.learning.entity.UserSignProgress;
import com.vsl.learning.entity.Verdict;
import com.vsl.learning.repository.PracticeAttemptRepository;
import com.vsl.learning.repository.SignLookupRepository;
import com.vsl.learning.repository.UserSignProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {

    // 2026-08-24T10:00:00+07:00 (Asia/Ho_Chi_Minh) -> ngày lịch VN "hôm nay" = 2026-08-24.
    private static final Instant NOW = Instant.parse("2026-08-24T03:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Long USER_ID = 7L;

    @Mock
    private PracticeAttemptRepository attempts;
    @Mock
    private UserSignProgressRepository progress;
    @Mock
    private SignLookupRepository signs;

    private ProgressService service;

    @BeforeEach
    void setUp() {
        service = new ProgressService(attempts, progress, signs, CLOCK);
    }

    // Việt Nam không có giờ mùa hè, offset +07:00 không đổi quanh năm, nên trừ N ngày trên
    // Instant tương đương trừ N ngày lịch VN, miễn giờ-trong-ngày giữ nguyên.
    private static Instant vnDaysAgo(int daysAgo) {
        return NOW.minus(daysAgo, java.time.temporal.ChronoUnit.DAYS);
    }

    @Test
    void ac10a_coLuotOD2D1VaHomNayThiStreakBang3() {
        List<Instant> timestamps = List.of(vnDaysAgo(2), vnDaysAgo(1), vnDaysAgo(0));
        assertThat(ProgressService.calculateStreakDays(timestamps, CLOCK)).isEqualTo(3);
    }

    @Test
    void ac10b_coLuotOD3D2D1NhungHomNayChuaLuyenThiVanBatDauTuHomQua() {
        List<Instant> timestamps = List.of(vnDaysAgo(3), vnDaysAgo(2), vnDaysAgo(1));
        assertThat(ProgressService.calculateStreakDays(timestamps, CLOCK)).isEqualTo(3);
    }

    @Test
    void ac10c_luotGanNhatLaD2ThiStreakBang0() {
        List<Instant> timestamps = List.of(vnDaysAgo(2));
        assertThat(ProgressService.calculateStreakDays(timestamps, CLOCK)).isEqualTo(0);
    }

    @Test
    void ac10d_homNayNhieuLuotVanChiDongGopMot() {
        List<Instant> timestamps = List.of(
                vnDaysAgo(0), vnDaysAgo(0).plusSeconds(60), vnDaysAgo(0).plusSeconds(120),
                vnDaysAgo(0).plusSeconds(180), vnDaysAgo(0).plusSeconds(240));
        assertThat(ProgressService.calculateStreakDays(timestamps, CLOCK)).isEqualTo(1);
    }

    @Test
    void khongCoLuotNaoThiStreakBang0() {
        assertThat(ProgressService.calculateStreakDays(List.of(), CLOCK)).isEqualTo(0);
    }

    @Test
    void ngatQuangGiuaChungVanCatDungTaiChoNgatKhongDemXuyenQua() {
        // D-4 và D-3 có lượt, D-2 KHÔNG có, D-1 và D có -> chỉ đếm D-1, D (streak = 2), không
        // được cộng dồn qua chỗ ngắt ở D-2.
        List<Instant> timestamps = List.of(vnDaysAgo(4), vnDaysAgo(3), vnDaysAgo(1), vnDaysAgo(0));
        assertThat(ProgressService.calculateStreakDays(timestamps, CLOCK)).isEqualTo(2);
    }

    @Test
    void getProgressGhepMaKyHieuVaTinhIsDueTheoDongHoTiem() {
        UserSignProgress dueNow = UserSignProgress.starting(USER_ID, 1L, NOW.minusSeconds(3600));
        dueNow.applyAttempt(3, NOW.minusSeconds(1), 82, true, NOW.minusSeconds(1));
        UserSignProgress notYetDue = UserSignProgress.starting(USER_ID, 2L, NOW.minusSeconds(3600));
        notYetDue.applyAttempt(2, NOW.plusSeconds(86400), 55, false, NOW.minusSeconds(1));

        when(progress.findByUserId(USER_ID)).thenReturn(List.of(dueNow, notYetDue));
        when(attempts.findByUserIdOrderByCreatedAtDesc(org.mockito.ArgumentMatchers.eq(USER_ID), any()))
                .thenReturn(List.of(new PracticeAttempt(USER_ID, 1L, 82, Verdict.PASS, "chao", 0.82f, NOW)));
        when(attempts.findAllCreatedAtByUserId(USER_ID)).thenReturn(List.of(NOW));
        when(signs.findAllById(any())).thenReturn(List.of(Sign.of(1L, "chao"), Sign.of(2L, "xin_loi")));

        ProgressResponse result = service.getProgress(USER_ID);

        assertThat(result.streakDays()).isEqualTo(1);
        assertThat(result.perSign()).hasSize(2);
        assertThat(result.perSign()).anySatisfy(dto -> {
            assertThat(dto.code()).isEqualTo("chao");
            assertThat(dto.isDue()).isTrue();
        });
        assertThat(result.perSign()).anySatisfy(dto -> {
            assertThat(dto.code()).isEqualTo("xin_loi");
            assertThat(dto.isDue()).isFalse();
        });
        assertThat(result.recentAttempts()).hasSize(1);
        assertThat(result.recentAttempts().get(0).code()).isEqualTo("chao");
        assertThat(result.recentAttempts().get(0).verdict()).isEqualTo(Verdict.PASS);
    }
}
