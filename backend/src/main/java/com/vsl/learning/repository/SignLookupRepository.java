package com.vsl.learning.repository;

import com.vsl.learning.entity.Sign;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Repository riêng của module learning lên bảng `signs` — KHÔNG import
// com.vsl.vocabulary.* (module đó do một agent khác dựng song song, xem plan Task 6/7).
public interface SignLookupRepository extends JpaRepository<Sign, Long> {
    Optional<Sign> findByCode(String code);
}
