package com.vsl.quality;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class QualityMigrationContractTest {

    private static final String MIGRATION =
            "/db/migration/V2026082301__quality_review_and_job_lifecycle.sql";

    @Test
    void migrationAddsQualityAuditAndDurableJobConstraints() throws IOException {
        try (InputStream stream = QualityMigrationContractTest.class.getResourceAsStream(MIGRATION)) {
            assertThat(stream).as("quality migration resource").isNotNull();
            String sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(sql)
                    .contains("clip_upload_reservations")
                    .contains("ck_clip_upload_reservation_expiry")
                    .contains("quality_metrics JSONB")
                    .contains("reviewed_by VARCHAR(255)")
                    .contains("reviewed_at TIMESTAMP WITH TIME ZONE")
                    .contains("error_code VARCHAR(64)")
                    .contains("updated_at TIMESTAMP WITH TIME ZONE")
                    .contains("job_uuid UUID")
                    .contains("uq_processing_jobs_clip_active")
                    .contains("ck_clips_quality_status")
                    .contains("idx_processing_jobs_recovery")
                    .contains("FOREIGN KEY (clip_id) REFERENCES clips(id)");
        }
    }
}
