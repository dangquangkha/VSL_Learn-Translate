package com.vsl.quality.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Objects;

@Repository
public class JdbcSignDirectory implements SignDirectory {

    private final JdbcTemplate jdbc;

    public JdbcSignDirectory(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc);
    }

    // EARS[FR-008]: A collected clip may pass integrity only for an existing vocabulary sign.
    @Override
    public boolean exists(Long signId) {
        if (signId == null || signId <= 0) {
            return false;
        }
        Boolean exists = jdbc.queryForObject(
                "SELECT COUNT(*) > 0 FROM signs WHERE id = ?", Boolean.class, signId);
        return Boolean.TRUE.equals(exists);
    }
}
