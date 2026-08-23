package com.vsl.collection.repository;

import com.vsl.collection.entity.ClipUploadReservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ClipUploadReservationRepository
        extends JpaRepository<ClipUploadReservation, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reservation from ClipUploadReservation reservation where reservation.id = :id")
    Optional<ClipUploadReservation> findByIdForUpdate(@Param("id") UUID id);
}
