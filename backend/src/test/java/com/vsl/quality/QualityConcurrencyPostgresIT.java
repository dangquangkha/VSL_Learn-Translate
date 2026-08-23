package com.vsl.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsl.collection.dto.ClipMetadataRequest;
import com.vsl.collection.entity.Clip;
import com.vsl.collection.event.ClipUploadCompletedEvent;
import com.vsl.collection.repository.ClipRepository;
import com.vsl.collection.service.ClipUploadReservationService;
import com.vsl.collection.service.CollectionService;
import com.vsl.collection.service.ParticipantCapabilityService;
import com.vsl.collection.service.R2KeyFormatter;
import com.vsl.common.api.ApiException;
import com.vsl.quality.service.AdminQualityService;
import com.vsl.quality.service.JdbcSignDirectory;
import com.vsl.quality.service.QualityService;
import com.vsl.quality.storage.ClipArtifactStorage;
import com.vsl.quality.worker.QualityJobCoordinator;
import com.vsl.quality.worker.QualityJobDispatcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

@DataJpaTest(properties = {
        "spring.datasource.url=${vsl.it.jdbcUrl:jdbc:postgresql://127.0.0.1:55432/vsl_test}",
        "spring.datasource.username=${vsl.it.user:vsl_test}",
        "spring.datasource.password=${vsl.it.password:vsl_test}",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=${vsl.it.flywayLocations:classpath:db/migration}"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({QualityService.class, AdminQualityService.class, QualityJobCoordinator.class,
        ClipUploadReservationService.class, CollectionService.class,
        ParticipantCapabilityService.class, JdbcSignDirectory.class,
        QualityConcurrencyPostgresIT.Config.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class QualityConcurrencyPostgresIT {

    private static final String PARTICIPANT_CODE = "P-CONCURRENCY-IT";
    private static final Long SIGN_ID = 7L;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private QualityService qualityService;
    @Autowired
    private AdminQualityService adminQualityService;
    @Autowired
    private ClipRepository clips;
    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private ClipUploadReservationService uploadReservations;
    @Autowired
    private CollectionService collectionService;
    @Autowired
    private ParticipantCapabilityService capabilities;

    @MockBean
    private ClipArtifactStorage storage;
    @MockBean
    private QualityJobDispatcher dispatcher;

    private Long participantId;
    private Long sessionId;
    private String participantCapability;
    private boolean createdSignsTable;

    @BeforeEach
    void setUp() {
        cleanFixtures();
        createdSignsTable = !tableExists("signs");
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS signs (
                    id BIGINT PRIMARY KEY
                )
                """);
        jdbc.update("INSERT INTO signs (id) VALUES (?) ON CONFLICT (id) DO NOTHING", SIGN_ID);
        ParticipantCapabilityService.IssuedCapability issued = capabilities.issue();
        participantCapability = issued.token();
        participantId = jdbc.queryForObject("""
                INSERT INTO participants (participant_code, upload_capability_hash)
                VALUES (?, ?)
                RETURNING id
                """, Long.class, PARTICIPANT_CODE, issued.hash());
        sessionId = jdbc.queryForObject("""
                INSERT INTO recording_sessions (session_code, participant_id, status)
                VALUES ('SES-CONCURRENCY-IT', ?, 'ACTIVE')
                RETURNING id
                """, Long.class, participantId);
    }

    @AfterEach
    void tearDown() {
        cleanFixtures();
        if (createdSignsTable) {
            jdbc.execute("DROP TABLE IF EXISTS signs");
        }
    }

    @Test
    void simultaneousCreatorsReturnOneDurableNonTerminalJob() throws Exception {
        Long clipId = insertClip("it_job_creation", "PENDING");

        List<QualityService.JobCreation> results = runConcurrently(
                () -> qualityService.createJobIfAbsent(clipId),
                () -> qualityService.createJobIfAbsent(clipId));

        assertThat(results).extracting(QualityService.JobCreation::jobId)
                .containsOnly(results.getFirst().jobId());
        assertThat(results).filteredOn(QualityService.JobCreation::created).hasSize(1);
        Integer activeJobs = jdbc.queryForObject("""
                SELECT COUNT(*) FROM processing_jobs
                WHERE clip_id = ? AND status IN ('PENDING', 'RUNNING')
                """, Integer.class, clipId);
        assertThat(activeJobs).isEqualTo(1);
    }

    @Test
    void clipEventPersistsJobInSameTransactionAndDispatchesOnlyAfterCommit() {
        AtomicReference<Long> clipId = new AtomicReference<>();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            Clip clip = new Clip();
            clip.setParticipantId(participantId);
            clip.setSignId(7L);
            clip.setLabel("it_transactional_handoff");
            clip.setFrameCount(60);
            clip.setQualityStatus(Clip.QualityStatus.PENDING);
            Clip saved = clips.save(clip);
            clipId.set(saved.getId());
            events.publishEvent(new ClipUploadCompletedEvent(saved.getId()));
        });

        UUID jobId = jdbc.queryForObject(
                "SELECT id FROM processing_jobs WHERE clip_id = ?", UUID.class, clipId.get());
        assertThat(jobId).isNotNull();
        verify(dispatcher).dispatch(jobId);
    }

    @Test
    void simultaneousReservationConsumersAllowExactlyOneClipIntentTransition()
            throws Exception {
        UUID uploadId = UUID.randomUUID();
        issueUploadPair(uploadId);

        List<String> outcomes = runConcurrently(
                () -> consumeOutcome(uploadId),
                () -> consumeOutcome(uploadId));

        assertThat(outcomes).containsExactlyInAnyOrder(
                "SUCCESS", "INVALID_CLIP_UPLOAD_INTENT");
        Integer consumed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM clip_upload_reservations
                WHERE id = ? AND consumed_at IS NOT NULL
                """, Integer.class, uploadId);
        assertThat(consumed).isEqualTo(1);
    }

    @Test
    void failedClipInsertRollsBackPairConsumption() {
        UUID uploadId = UUID.randomUUID();
        issueUploadPair(uploadId);
        ClipMetadataRequest invalid = clipRequest(uploadId, null);

        assertThatThrownBy(() -> collectionService.recordClipMetadata(
                invalid, participantCapability))
                .isInstanceOf(RuntimeException.class);
        Instant consumedAt = jdbc.queryForObject("""
                SELECT consumed_at FROM clip_upload_reservations WHERE id = ?
                """, Instant.class, uploadId);
        assertThat(consumedAt).isNull();

        Long clipId = collectionService.recordClipMetadata(
                clipRequest(uploadId, "it_pair_after_rollback"),
                participantCapability).getId();
        assertThat(clipId).isPositive();
    }

    @Test
    void expiredReservationPairCannotCreateClip() {
        UUID uploadId = UUID.randomUUID();
        issueUploadPair(uploadId);
        jdbc.update("""
                UPDATE clip_upload_reservations
                SET created_at = TIMESTAMP WITH TIME ZONE '2026-08-22 23:00:00+00',
                    expires_at = TIMESTAMP WITH TIME ZONE '2026-08-22 23:59:59+00'
                WHERE id = ?
                """, uploadId);

        assertThatThrownBy(() -> collectionService.recordClipMetadata(
                clipRequest(uploadId, "it_expired_pair"), participantCapability))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code())
                                .isEqualTo("INVALID_CLIP_UPLOAD_INTENT"));
        Integer clipCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM clips WHERE label = 'it_expired_pair'", Integer.class);
        assertThat(clipCount).isZero();
    }

    @Test
    void successfulPairConsumptionClipAndQualityJobCommitTogether() {
        UUID uploadId = UUID.randomUUID();
        issueUploadPair(uploadId);

        Long clipId = collectionService.recordClipMetadata(
                clipRequest(uploadId, "it_pair_handoff"), participantCapability).getId();

        Instant consumedAt = jdbc.queryForObject("""
                SELECT consumed_at FROM clip_upload_reservations WHERE id = ?
                """, Instant.class, uploadId);
        Integer jobs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM processing_jobs WHERE clip_id = ?",
                Integer.class, clipId);
        assertThat(consumedAt).isEqualTo(Instant.parse("2026-08-23T00:00:00Z"));
        assertThat(jobs).isEqualTo(1);
    }

    @Test
    void staleRunningJobIsLockedAndReturnedToPersistentPendingQueue() {
        Long clipId = insertClip("it_stale_recovery", "PENDING");
        QualityService.JobCreation creation = qualityService.createJobIfAbsent(clipId);
        QualityService.JobAttempt attempt = qualityService.claimPending(creation.jobId()).orElseThrow();
        jdbc.update("""
                UPDATE processing_jobs
                SET updated_at = TIMESTAMP WITH TIME ZONE '2026-08-22 23:55:00+00'
                WHERE id = ?
                """, creation.jobId());

        boolean recovered = qualityService.recoverNextStale(
                Instant.parse("2026-08-22T23:58:00Z"));

        assertThat(recovered).isTrue();
        assertThat(attempt.attempt()).isEqualTo(1);
        String status = jdbc.queryForObject(
                "SELECT status FROM processing_jobs WHERE id = ?", String.class, creation.jobId());
        String errorCode = jdbc.queryForObject(
                "SELECT error_code FROM processing_jobs WHERE id = ?", String.class, creation.jobId());
        assertThat(status).isEqualTo("PENDING");
        assertThat(errorCode).isEqualTo("QUALITY_JOB_STALE");
        assertThat(qualityService.pendingJobIds(100)).contains(creation.jobId());
    }

    @Test
    void simultaneousAdminReviewsAllowExactlyOneTerminalTransition() throws Exception {
        Long clipId = insertClip("it_admin_review", "NEEDS_REVIEW");

        List<String> outcomes = runConcurrently(
                () -> reviewOutcome(clipId, "ACCEPTED", null, "admin-a@example.com"),
                () -> reviewOutcome(clipId, "REJECTED", "invalid trajectory", "admin-b@example.com"));

        assertThat(outcomes).containsExactlyInAnyOrder("SUCCESS", "INVALID_QUALITY_TRANSITION");
        String status = jdbc.queryForObject(
                "SELECT quality_status FROM clips WHERE id = ?", String.class, clipId);
        assertThat(status).isIn("ACCEPTED", "REJECTED");
    }

    private String reviewOutcome(
            Long clipId, String decision, String reason, String reviewer) {
        try {
            adminQualityService.review(clipId, decision, reason, reviewer);
            return "SUCCESS";
        } catch (ApiException exception) {
            return exception.code();
        }
    }

    private String consumeOutcome(UUID uploadId) {
        try {
            uploadReservations.consumePair(
                    uploadId,
                    videoKey(uploadId),
                    landmarkKey(uploadId),
                    PARTICIPANT_CODE,
                    participantCapability,
                    "SES-CONCURRENCY-IT",
                    SIGN_ID);
            return "SUCCESS";
        } catch (ApiException exception) {
            return exception.code();
        }
    }

    private void issueUploadPair(UUID uploadId) {
        Instant expiresAt = Instant.parse("2026-08-23T00:15:00Z");
        uploadReservations.reserve(
                uploadId,
                videoKey(uploadId),
                PARTICIPANT_CODE,
                participantCapability,
                sessionId,
                SIGN_ID,
                "VIDEO",
                expiresAt);
        uploadReservations.reserve(
                uploadId,
                landmarkKey(uploadId),
                PARTICIPANT_CODE,
                participantCapability,
                sessionId,
                SIGN_ID,
                "LANDMARK",
                expiresAt);
    }

    private static ClipMetadataRequest clipRequest(UUID uploadId, String label) {
        ClipMetadataRequest request = new ClipMetadataRequest();
        request.setUploadId(uploadId);
        request.setSessionCode("SES-CONCURRENCY-IT");
        request.setParticipantCode(PARTICIPANT_CODE);
        request.setSignId(SIGN_ID);
        request.setLabel(label);
        request.setR2VideoKey(videoKey(uploadId));
        request.setR2LandmarkKey(landmarkKey(uploadId));
        request.setDurationSeconds(2.0);
        request.setFrameCount(60);
        request.setFps(30.0);
        return request;
    }

    private static String videoKey(UUID uploadId) {
        return R2KeyFormatter.formatUploadKey(
                PARTICIPANT_CODE, "VIDEO", uploadId.toString());
    }

    private static String landmarkKey(UUID uploadId) {
        return R2KeyFormatter.formatUploadKey(
                PARTICIPANT_CODE, "LANDMARK", uploadId.toString());
    }

    private Long insertClip(String label, String status) {
        return jdbc.queryForObject("""
                INSERT INTO clips (
                    participant_id, sign_id, label, frame_count, quality_status, quality_metrics
                ) VALUES (?, 7, ?, 60, ?, CAST('{}' AS jsonb))
                RETURNING id
                """, Long.class, participantId, label, status);
    }

    private void cleanFixtures() {
        jdbc.update("DELETE FROM processing_jobs WHERE clip_id IN "
                + "(SELECT id FROM clips WHERE label LIKE 'it_%')");
        jdbc.update("DELETE FROM clips WHERE label LIKE 'it_%'");
        jdbc.update("DELETE FROM clip_upload_reservations WHERE participant_id IN "
                + "(SELECT id FROM participants WHERE participant_code = ?)", PARTICIPANT_CODE);
        jdbc.update("DELETE FROM recording_sessions WHERE participant_id IN "
                + "(SELECT id FROM participants WHERE participant_code = ?)", PARTICIPANT_CODE);
        jdbc.update("DELETE FROM participants WHERE participant_code = ?", PARTICIPANT_CODE);
        if (tableExists("signs")) {
            jdbc.update("DELETE FROM signs WHERE id = ?", SIGN_ID);
        }
    }

    private boolean tableExists(String tableName) {
        Boolean exists = jdbc.queryForObject("""
                SELECT to_regclass(?) IS NOT NULL
                """, Boolean.class, "public." + tableName);
        return Boolean.TRUE.equals(exists);
    }

    private static <T> List<T> runConcurrently(Callable<T> first, Callable<T> second)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<T> firstFuture = executor.submit(gated(first, ready, start));
            Future<T> secondFuture = executor.submit(gated(second, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(firstFuture.get(10, TimeUnit.SECONDS),
                    secondFuture.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private static <T> Callable<T> gated(
            Callable<T> delegate, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent test start timed out");
            }
            return delegate.call();
        };
    }

    @TestConfiguration
    static class Config {

        @Bean
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-08-23T00:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        ObjectMapper testObjectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }
    }
}
