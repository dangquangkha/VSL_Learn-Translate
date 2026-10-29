package com.vsl.vocabulary.repository;

import com.vsl.vocabulary.entity.Sign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SignRepository extends JpaRepository<Sign, Long> {
    Optional<Sign> findByCode(String code);
    List<Sign> findByTopicOrderByDisplayOrder(String topic);
}
