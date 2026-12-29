package io.github.kenkanike.meteor.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SchemaMigrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void liquibaseCreatesEveryTable() {
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);

        assertThat(tables).contains("app_user", "runner", "target", "test_plan", "run", "run_manifest",
                "run_metric", "run_error", "ai_report", "audit_event")
                .doesNotContain("user_ai_key");
    }

    @Test
    void deletingAUserRemovesTheirData() {
        jdbc.update("insert into app_user (id, clerk_user_id, login, created_at) values "
                + "('00000000-0000-0000-0000-000000000001', 'user_1', 'someone', now())");
        jdbc.update("insert into target (id, user_id, host, method, challenge_hash, status, created_at) values "
                + "('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', "
                + "'example.com', 'DNS', repeat('a', 64), 'PENDING', now())");

        jdbc.update("delete from app_user where id = '00000000-0000-0000-0000-000000000001'");

        assertThat(jdbc.queryForObject("select count(*) from target", Integer.class)).isZero();
    }
}
