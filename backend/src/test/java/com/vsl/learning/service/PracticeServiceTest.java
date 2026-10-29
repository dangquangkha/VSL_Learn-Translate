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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PracticeServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-24T03:00:00Z");
    private static final Long USER_ID = 42L;
    private static final Long OTHER_USER_ID = 999L;

    @Mock
    private PracticeAttemptRepository attempts;
    @Mock
    private UserSignProgressRepository progress;
    @Mock
    private SignLookupRepository signs;

    private PracticeService service;

    @BeforeEach
    void setUp() {
        service = new PracticeService(attempts, progress, signs, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void chuaDungDuaBacVe1VaDueAtBangThoiDiemLuyen() {
        Sign chao = signWith(1L, "chao");
        when(signs.findByCode("chao")).thenReturn(Optional.of(chao));
        UserSignProgress existing = UserSignProgress.starting(USER_ID, 1L, NOW.minusSeconds(3600));
        ReflectionTestUtils.setField(existing, "leitnerBox", (short) 3);
        when(progress.findById(new UserSignProgressId(USER_ID, 1L))).thenReturn(Optional.of(existing));
        when(attempts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(progress.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PracticeAttemptResponse result = service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("chao", 20, "xin_loi", 0.4));

        assertThat(result.verdict()).isEqualTo(Verdict.FAIL);
        assertThat(result.leitnerBox()).isEqualTo(1);
        assertThat(result.dueAt()).isEqualTo(NOW);
    }

    @Test
    void danhTinhLayTuThamSoUserIdKhongLayTuBody() {
        Sign chao = signWith(1L, "chao");
        when(signs.findByCode("chao")).thenReturn(Optional.of(chao));
        when(progress.findById(any())).thenReturn(Optional.empty());
        when(attempts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(progress.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // DTO chỉ có 4 trường (signCode, score, predictedLabel, confidence) — không có chỗ
        // cho client nhét userId, nhưng service vẫn phải dùng đúng userId truyền vào tham số,
        // không phải một giá trị nào khác client có thể đã cố gắng gửi kèm.
        service.recordAttempt(USER_ID, new PracticeAttemptRequest("chao", 80, "chao", 0.8));

        ArgumentCaptor<PracticeAttempt> captor = ArgumentCaptor.forClass(PracticeAttempt.class);
        verify(attempts).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(captor.getValue().getUserId()).isNotEqualTo(OTHER_USER_ID);
    }

    @Test
    void diem150BiTuChoi400KhongDungBangSignCungKhongGhiLuot() {
        assertThatThrownBy(() -> service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("chao", 150, "chao", 0.9)))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.status().value()).isEqualTo(400));

        verify(signs, never()).findByCode(any());
        verify(attempts, never()).save(any());
    }

    @Test
    void diemAmCungBiTuChoi400() {
        assertThatThrownBy(() -> service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("chao", -1, "chao", 0.9)))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.status().value()).isEqualTo(400));
    }

    @Test
    void signCodeLaKhongTonTaiTra404VaKhongTaoKyHieuMoi() {
        when(signs.findByCode("khong_ton_tai")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("khong_ton_tai", 80, "chao", 0.8)))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.status().value()).isEqualTo(404));

        verify(attempts, never()).save(any());
        verify(progress, never()).save(any());
    }

    @Test
    void verdictLuonTuTinhTuScoreKhongNhanTuClient() {
        Sign chao = signWith(1L, "chao");
        when(signs.findByCode("chao")).thenReturn(Optional.of(chao));
        when(progress.findById(any())).thenReturn(Optional.empty());
        when(attempts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(progress.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PracticeAttemptResponse result = service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("chao", 82, "chao", 0.82));

        assertThat(result.score()).isEqualTo(82);
        assertThat(result.verdict()).isEqualTo(Verdict.PASS);
    }

    @Test
    void luotDauTienBatDauTuBac1RoiApDungChuyenBac() {
        Sign chao = signWith(1L, "chao");
        when(signs.findByCode("chao")).thenReturn(Optional.of(chao));
        when(progress.findById(new UserSignProgressId(USER_ID, 1L))).thenReturn(Optional.empty());
        when(attempts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(progress.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PracticeAttemptResponse result = service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("chao", 90, "chao", 0.9));

        assertThat(result.leitnerBox()).isEqualTo(2);
        assertThat(result.dueAt()).isEqualTo(NOW.plusSeconds(86400));
    }

    @Test
    void ganDungGiuNguyenBacHienTai() {
        Sign chao = signWith(1L, "chao");
        when(signs.findByCode("chao")).thenReturn(Optional.of(chao));
        UserSignProgress existing = UserSignProgress.starting(USER_ID, 1L, NOW.minusSeconds(3600));
        ReflectionTestUtils.setField(existing, "leitnerBox", (short) 3);
        when(progress.findById(new UserSignProgressId(USER_ID, 1L))).thenReturn(Optional.of(existing));
        when(attempts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(progress.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PracticeAttemptResponse result = service.recordAttempt(USER_ID,
                new PracticeAttemptRequest("chao", 55, "chao", 0.55));

        assertThat(result.verdict()).isEqualTo(Verdict.NEAR);
        assertThat(result.leitnerBox()).isEqualTo(3);
    }

    private static Sign signWith(Long id, String code) {
        return Sign.of(id, code);
    }
}
