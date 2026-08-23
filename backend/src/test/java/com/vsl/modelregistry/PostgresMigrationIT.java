package com.vsl.modelregistry;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PostgresMigrationIT {

    @Test
    void allMigrationsApplyAndDatabaseEnforcesRegistryAndQualityInvariants() {
        String url = System.getProperty("vsl.it.jdbcUrl", "jdbc:postgresql://127.0.0.1:55432/vsl_test");
        String user = System.getProperty("vsl.it.user", "vsl_test");
        String password = System.getProperty("vsl.it.password", "vsl_test");
        String[] locations = System.getProperty("vsl.it.flywayLocations", "classpath:db/migration")
                .split(",");
        int expectedMigrations = Integer.getInteger("vsl.it.expectedMigrations", 5);
        Flyway preQualityFlyway = Flyway.configure()
                .dataSource(url, user, password)
                .cleanDisabled(false)
                .locations(locations)
                .target(MigrationVersion.fromVersion("4"))
                .load();
        preQualityFlyway.clean();

        assertThat(preQualityFlyway.migrate().migrationsExecuted).isEqualTo(4);

        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, user, password));
        Long legacyClipId = insertLegacyQualityJob(jdbc);

        Flyway flyway = Flyway.configure()
                .dataSource(url, user, password)
                .locations(locations)
                .load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(expectedMigrations - 4);

        Integer requiredColumns = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name = 'model_versions'
                  AND column_name IN (
                    'id', 'semver', 'r2_key', 'labels_hash', 'artifact_sha256',
                    'input_signature', 'metrics', 'release_eligible',
                    'validation_results', 'is_active', 'created_at'
                  )
                """, Integer.class);
        assertThat(requiredColumns).isEqualTo(11);

        insertModel(jdbc, "1.0.0", true, true);
        assertThatThrownBy(() -> insertModel(jdbc, "1.1.0", true, true))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertModel(jdbc, "2.0.0", false, true))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertQualitySchema(jdbc, legacyClipId);
    }

    private static Long insertLegacyQualityJob(JdbcTemplate jdbc) {
        Long participantId = jdbc.queryForObject("""
                INSERT INTO participants (participant_code)
                VALUES (?)
                RETURNING id
                """, Long.class, "P-MIGRATION-IT");
        Long clipId = jdbc.queryForObject("""
                INSERT INTO clips (participant_id, label)
                VALUES (?, ?)
                RETURNING id
                """, Long.class, participantId, "xin_chao");
        Long legacyJobId = jdbc.queryForObject("""
                INSERT INTO processing_jobs (clip_id)
                VALUES (?)
                RETURNING id
                """, Long.class, clipId);
        assertThat(legacyJobId).isPositive();
        return clipId;
    }

    private static void assertQualitySchema(JdbcTemplate jdbc, Long legacyClipId) {
        String processingJobIdType = jdbc.queryForObject("""
                SELECT data_type
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name = 'processing_jobs'
                  AND column_name = 'id'
                """, String.class);
        assertThat(processingJobIdType).isEqualTo("uuid");

        Integer qualityColumns = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND (
                    (table_name = 'clips' AND column_name IN ('quality_metrics', 'reviewed_by', 'reviewed_at'))
                    OR
                    (table_name = 'processing_jobs' AND column_name IN ('error_code', 'updated_at'))
                    OR
                    (table_name = 'participants' AND column_name = 'upload_capability_hash')
                    OR
                    (table_name = 'clip_upload_reservations' AND column_name IN (
                        'participant_id', 'session_id', 'sign_id',
                        'video_r2_key', 'landmark_r2_key', 'expires_at', 'consumed_at'
                    ))
                  )
                """, Integer.class);
        assertThat(qualityColumns).isEqualTo(13);

        UUID jobId = jdbc.queryForObject("""
                SELECT id
                FROM processing_jobs
                WHERE clip_id = ?
                """, UUID.class, legacyClipId);
        assertThat(jobId).isNotNull();

        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO processing_jobs (clip_id) VALUES (?)", legacyClipId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO processing_jobs (clip_id, attempts, status) VALUES (?, 4, 'FAILED')", legacyClipId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO processing_jobs (clip_id, status) VALUES (?, 'FAILED')", Long.MAX_VALUE))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE clips SET quality_status = 'UNKNOWN' WHERE id = ?", legacyClipId))
                .isInstanceOf(DataIntegrityViolationException.class);

        Long participantId = jdbc.queryForObject(
                "SELECT participant_id FROM clips WHERE id = ?", Long.class, legacyClipId);
        Long sessionId = jdbc.queryForObject("""
                INSERT INTO recording_sessions (session_code, participant_id)
                VALUES ('SES-MIGRATION-IT', ?)
                RETURNING id
                """, Long.class, participantId);
        UUID reservationId = UUID.randomUUID();
        String reservationKey = "landmarks/P-MIGRATION-IT/clip_123.bin";
        jdbc.update("""
                INSERT INTO clip_upload_reservations (
                    id, participant_id, session_id, sign_id, landmark_r2_key, expires_at
                ) VALUES (?, ?, ?, 7, ?, CURRENT_TIMESTAMP + INTERVAL '15 minutes')
                """, reservationId, participantId, sessionId, reservationKey);
        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO clip_upload_reservations (
                            id, participant_id, session_id, sign_id, landmark_r2_key, expires_at
                        ) VALUES (?, ?, ?, 7, ?, CURRENT_TIMESTAMP + INTERVAL '15 minutes')
                        """, UUID.randomUUID(), participantId, sessionId, reservationKey))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO clip_upload_reservations (
                            id, participant_id, session_id, sign_id,
                            video_r2_key, created_at, expires_at
                        ) VALUES (?, ?, ?, 7, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, UUID.randomUUID(), participantId, sessionId,
                        "clips/P-MIGRATION-IT/expired.webm"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO clip_upload_reservations (
                            id, participant_id, session_id, sign_id, expires_at
                        ) VALUES (?, ?, ?, 7, CURRENT_TIMESTAMP + INTERVAL '15 minutes')
                        """, UUID.randomUUID(), participantId, sessionId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                        UPDATE participants
                        SET upload_capability_hash = 'not-a-sha256'
                        WHERE id = ?
                        """, participantId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void insertModel(JdbcTemplate jdbc, String semver,
                                    boolean releaseEligible, boolean active) {
        String hash = "a".repeat(64);
        jdbc.update("""
                INSERT INTO model_versions (
                    id, semver, r2_key, labels_hash, artifact_sha256,
                    input_signature, metrics, release_eligible,
                    validation_results, is_active
                ) VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?, CAST(? AS jsonb), ?)
                """, UUID.randomUUID(), semver, "models/" + semver + "/model.onnx", hash, hash,
                "{}", "{}", releaseEligible, "{}", active);
    }
}
