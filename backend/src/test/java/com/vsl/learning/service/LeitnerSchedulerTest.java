package com.vsl.learning.service;

import com.vsl.learning.entity.Verdict;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;

class LeitnerSchedulerTest {

    @Test void diem70TroLenLaDat() {
        assertThat(LeitnerScheduler.verdictFor(70)).isEqualTo(Verdict.PASS);
        assertThat(LeitnerScheduler.verdictFor(100)).isEqualTo(Verdict.PASS);
    }

    @Test void diem40Den69LaGanDung() {
        assertThat(LeitnerScheduler.verdictFor(40)).isEqualTo(Verdict.NEAR);
        assertThat(LeitnerScheduler.verdictFor(69)).isEqualTo(Verdict.NEAR);
    }

    @Test void duoi40LaChuaDung() {
        assertThat(LeitnerScheduler.verdictFor(39)).isEqualTo(Verdict.FAIL);
        assertThat(LeitnerScheduler.verdictFor(0)).isEqualTo(Verdict.FAIL);
    }

    @Test void datThiLenMotBacVaChanTranTaiBac5() {
        assertThat(LeitnerScheduler.nextBox(1, Verdict.PASS)).isEqualTo(2);
        assertThat(LeitnerScheduler.nextBox(5, Verdict.PASS)).isEqualTo(5);
    }

    @Test void ganDungThiGiuNguyenBac() {
        assertThat(LeitnerScheduler.nextBox(3, Verdict.NEAR)).isEqualTo(3);
    }

    @Test void chuaDungThiVeBac1() {
        assertThat(LeitnerScheduler.nextBox(5, Verdict.FAIL)).isEqualTo(1);
    }

    @Test void gianCachDungTheoBac() {
        Instant t = Instant.parse("2026-08-23T10:00:00Z");
        assertThat(LeitnerScheduler.dueAt(t, 1)).isEqualTo(t);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 2)).toDays()).isEqualTo(1);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 3)).toDays()).isEqualTo(3);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 4)).toDays()).isEqualTo(7);
        assertThat(Duration.between(t, LeitnerScheduler.dueAt(t, 5)).toDays()).isEqualTo(14);
    }
}
