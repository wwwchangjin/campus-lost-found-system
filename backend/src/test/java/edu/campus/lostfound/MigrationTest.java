package edu.campus.lostfound;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.*;

class MigrationTest {
    @Test
    void emptyDatabaseCanRestartWithoutImportingFixtures() {
        try (var db = new PostgreSQLContainer("postgres:17-alpine")) {
            db.start();
            var ds = new DriverManagerDataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword());
            var jdbc = new JdbcTemplate(ds);
            Flyway.configure().dataSource(ds).target("2").load().migrate();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM user_account", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT to_regclass('login_attempt') IS NULL", Boolean.class)).isTrue();
            jdbc.update("INSERT INTO user_account(campus_identity_key) VALUES ('sample')");
            assertThatThrownBy(() -> jdbc.update("INSERT INTO user_account(campus_identity_key) VALUES ('sample')"))
                    .isInstanceOf(DataIntegrityViolationException.class);
            jdbc.update("""
                INSERT INTO file_object(owner_id,purpose,storage_key,mime_type,size_bytes,sha256_hex)
                SELECT account_id,'PUBLIC_IMAGE','a','image/png',50,repeat('a',64) FROM user_account
                """);
            jdbc.update("""
                INSERT INTO lost_item_post(publisher_id,category,lost_at,lost_location,description)
                SELECT account_id,'其他',now(),'教学楼','盒子' FROM user_account
                """);
            String attach = """
                INSERT INTO post_image(file_id,target_type,target_id)
                SELECT file_id,'LOST_POST',post_id FROM file_object CROSS JOIN lost_item_post
                """;
            jdbc.update("UPDATE file_object SET purpose='EVIDENCE'");
            assertThatThrownBy(() -> jdbc.update(attach)).isInstanceOf(DataIntegrityViolationException.class);
            jdbc.update("UPDATE file_object SET purpose='PUBLIC_IMAGE', status='DELETED', deleted_at=now()");
            assertThatThrownBy(() -> jdbc.update(attach)).isInstanceOf(DataIntegrityViolationException.class);
            jdbc.update("UPDATE file_object SET status='ACTIVE', deleted_at=NULL");
            jdbc.update("INSERT INTO user_account(campus_identity_key) VALUES ('other')");
            jdbc.update("""
                UPDATE lost_item_post SET publisher_id =
                    (SELECT account_id FROM user_account WHERE campus_identity_key='other')
                """);
            assertThatThrownBy(() -> jdbc.update(attach)).isInstanceOf(DataIntegrityViolationException.class);
            jdbc.update("UPDATE lost_item_post SET publisher_id=(SELECT owner_id FROM file_object)");
            jdbc.update(attach);
            assertThatThrownBy(() -> jdbc.update("UPDATE file_object SET status='DELETED', deleted_at=now()"))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update(attach)).isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("DELETE FROM file_object"))
                    .isInstanceOf(DataIntegrityViolationException.class);
            var flyway = Flyway.configure().dataSource(ds).load();
            flyway.migrate();
            flyway.validate();
            assertThat(flyway.migrate().migrationsExecuted).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM post_image WHERE lost_ref=target_id",
                    Integer.class)).isEqualTo(1);
            assertThatThrownBy(() -> jdbc.update("DELETE FROM lost_item_post"))
                    .isInstanceOf(DataIntegrityViolationException.class);
            jdbc.execute("CREATE SCHEMA m1_dev");
            jdbc.execute("CREATE TABLE m1_dev.user_account(legacy_id int)");
            var legacy = Flyway.configure().dataSource(ds).defaultSchema("m1_dev").load();
            assertThatThrownBy(legacy::migrate).isInstanceOf(FlywayException.class)
                    .hasMessageContaining("non-empty");
        }
    }
}
