package com.vsl.quality.repository;

import com.vsl.quality.entity.ProcessingJob;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface ProcessingJobRepository extends JpaRepository<ProcessingJob, UUID> {

    Optional<ProcessingJob> findFirstByClipIdAndStatusIn(
            Long clipId, Collection<ProcessingJob.Status> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from ProcessingJob job where job.id = :id")
    Optional<ProcessingJob> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = """
            SELECT *
            FROM processing_jobs
            WHERE status = 'RUNNING' AND updated_at <= :staleBefore
            ORDER BY created_at, id
            FOR UPDATE SKIP LOCKED
            LIMIT 1
            """, nativeQuery = true)
    Optional<ProcessingJob> findNextStaleRunningForUpdate(@Param("staleBefore") Instant staleBefore);

    @Query("select job.id from ProcessingJob job where job.status = 'PENDING' order by job.createdAt, job.id")
    java.util.List<UUID> findPendingJobIds(Pageable pageable);

    long countByStatus(ProcessingJob.Status status);
}
