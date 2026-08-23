package com.vsl.quality.landmark;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VslmParserTest {

    private final VslmParser parser = new VslmParser(new ObjectMapper());

    @Test
    void parsesCanonicalLittleEndianLayoutAndMeasuresTrajectory() {
        VslmData parsed = parser.parse(VslmFixture.valid(0f, 1f, 2f));

        assertThat(parsed.frameCount()).isEqualTo(3);
        assertThat(parsed.labelIndex()).isEqualTo(7);
        assertThat(parsed.timestampsMonotonic()).isTrue();
        assertThat(parsed.durationSeconds()).isEqualTo(2.0);
        assertThat(parsed.trajectoryScore()).hasValue(1.0);
    }

    @Test
    void preservesParseabilityWhileReportingNonMonotonicTimestamps() {
        VslmData parsed = parser.parse(VslmFixture.valid(0f, 1f, 0.5f));

        assertThat(parsed.timestampsMonotonic()).isFalse();
    }

    @Test
    void rejectsTruncatedPayload() {
        byte[] complete = VslmFixture.valid(0f, 1f);
        byte[] truncated = Arrays.copyOf(complete, complete.length - 1);

        assertThatThrownBy(() -> parser.parse(truncated))
                .isInstanceOf(VslmFormatException.class)
                .hasMessageContaining("length");
    }
}
