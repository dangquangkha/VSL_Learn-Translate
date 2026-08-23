package com.vsl;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.DataSourceBuilder;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Bắt lỗi cấu trúc migration: trùng số version và sai thứ tự.
 *
 * <p><b>Vì sao cần test này.</b> {@code ApplicationContextTest} đặt
 * {@code spring.flyway.enabled=false} nên không migration nào được phân giải
 * trong test. Hậu quả: hai file cùng version 3 đã lọt vào main qua PR #6
 * ({@code V3__init_collection_schema.sql}) và PR #13
 * ({@code V3__model_versions_and_processing_jobs.sql}) mà 111 test vẫn xanh.
 * Trên Postgres thật Flyway từ chối khởi động.
 *
 * <p><b>Vì sao chỉ phân giải chứ không thi hành.</b> Test này gọi
 * {@code flyway.info()} — đủ để kích hoạt
 * {@code CompositeMigrationResolver.checkForIncompatibilities()}, tức là chỗ
 * bắt trùng version — nhưng không chạy SQL. Không thi hành được vì
 * {@code V2__seed_admin_user.sql} dùng {@code ON CONFLICT ... DO NOTHING},
 * cú pháp riêng của Postgres mà H2 kể cả ở {@code MODE=PostgreSQL} cũng không
 * hiểu (SQL state 42000). Kiểm thử toàn bộ đường thi hành cần Postgres thật
 * qua Testcontainers — nằm ngoài phạm vi spec 008.
 */
class MigrationIntegrityTest {

    private DataSource h2() {
        return DataSourceBuilder.create()
                .url("jdbc:h2:mem:vsl-migration-" + System.nanoTime()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
                .driverClassName("org.h2.Driver")
                .username("sa")
                .password("")
                .build();
    }

    private Flyway flyway() {
        return Flyway.configure()
                .dataSource(h2())
                .locations("classpath:db/migration")
                .load();
    }

    @Test
    void khongCoHaiMigrationTrungSoVersion() {
        // flyway.info() phân giải toàn bộ migration và ném FlywayException
        // "Found more than one migration with version N" nếu có trùng.
        assertThatCode(() -> flyway().info().all()).doesNotThrowAnyException();
    }

    @Test
    void phanGiaiDuocTatCaMigrationVaSoVersionTangDan() {
        MigrationInfo[] all = flyway().info().all();

        assertThat(all)
                .as("phải tìm thấy migration trong classpath:db/migration")
                .isNotEmpty();

        List<String> versions = new ArrayList<>();
        for (MigrationInfo info : all) {
            versions.add(info.getVersion().toString());
        }

        assertThat(versions)
                .as("mỗi số version chỉ được xuất hiện một lần")
                .doesNotHaveDuplicates();

        // flyway.info() trả về theo đúng thứ tự sẽ thi hành; kiểm tra thứ tự
        // đó thực sự tăng dần để một file đánh số lùi không lọt qua.
        for (int i = 1; i < all.length; i++) {
            assertThat(all[i].getVersion())
                    .as("version phải tăng dần: %s sau %s",
                            all[i].getVersion(), all[i - 1].getVersion())
                    .isGreaterThan(all[i - 1].getVersion());
        }
    }
}
