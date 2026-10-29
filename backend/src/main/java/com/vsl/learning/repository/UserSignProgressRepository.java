package com.vsl.learning.repository;

import com.vsl.learning.entity.UserSignProgress;
import com.vsl.learning.entity.UserSignProgressId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserSignProgressRepository extends JpaRepository<UserSignProgress, UserSignProgressId> {
    List<UserSignProgress> findByUserId(Long userId);
}
