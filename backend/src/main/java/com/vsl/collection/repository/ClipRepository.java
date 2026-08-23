package com.vsl.collection.repository;

import com.vsl.collection.entity.Clip;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClipRepository extends JpaRepository<Clip, Long>, JpaSpecificationExecutor<Clip> {
    List<Clip> findBySessionId(Long sessionId);
    List<Clip> findByParticipantId(Long participantId);
    List<Clip> findByLabel(String label);
    List<Clip> findByQualityStatus(Clip.QualityStatus qualityStatus);
    List<Clip> findBySignIdAndQualityStatusAndIdNot(
            Long signId, Clip.QualityStatus qualityStatus, Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select clip from Clip clip where clip.id = :id")
    Optional<Clip> findByIdForUpdate(@Param("id") Long id);
    long countByParticipantIdAndLabel(Long participantId, String label);
}
