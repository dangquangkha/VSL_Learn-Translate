package com.vsl.quality.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcSignDirectoryTest {

    @Test
    void checksSignExistenceAgainstVocabularyTable() {
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:quality-signs;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("DROP TABLE IF EXISTS signs");
        jdbc.execute("CREATE TABLE signs (id BIGINT PRIMARY KEY)");
        jdbc.update("INSERT INTO signs (id) VALUES (?)", 7L);
        JdbcSignDirectory directory = new JdbcSignDirectory(jdbc);

        assertThat(directory.exists(7L)).isTrue();
        assertThat(directory.exists(8L)).isFalse();
        assertThat(directory.exists(null)).isFalse();
    }
}
