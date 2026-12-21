package com.library.integration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

/**
 * Base class for integration tests. Each Maven run starts from an empty schema
 * (a freshly wiped {@code library_test} when {@code TEST_DB_URL} is set, or a
 * Testcontainers MySQL 8 container otherwise), and every test method resets the
 * mutable tables back to the seed rows so tests cannot leak state into each other.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    private static final String DEFAULT_PASSWORD = "library123";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    static final TestDatabase DATABASE = TestDatabase.start();

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DATABASE.url);
        registry.add("spring.datasource.username", () -> DATABASE.username);
        registry.add("spring.datasource.password", () -> DATABASE.password);
    }

    @org.junit.jupiter.api.BeforeEach
    void resetMutableTables() {
        jdbcTemplate.update("delete from fine");
        jdbcTemplate.update("delete from borrow_record");
        jdbcTemplate.update("delete from operation_log");
        jdbcTemplate.update("delete from book where id > 103");
        jdbcTemplate.update("delete from reader where id > 1");
        jdbcTemplate.update("delete from sys_user where id > 3");
        jdbcTemplate.update("update book_category set parent_id = null where id > 5");
        jdbcTemplate.update("delete from book_category where id > 5");
        jdbcTemplate.update("update book set total_stock = case id when 101 then 5 when 102 then 3 when 103 then 4 else total_stock end, "
                + "available_stock = case id when 101 then 5 when 102 then 3 when 103 then 4 else available_stock end, status = 1 "
                + "where id in (101, 102, 103)");
        jdbcTemplate.update("update reader set status = 1 where id = 1");
        jdbcTemplate.update("update sys_user set status = 1 where id in (1, 2, 3)");
    }

    static final class TestDatabase {
        final String url;
        final String username;
        final String password;

        private TestDatabase(String url, String username, String password) {
            this.url = url;
            this.username = username;
            this.password = password;
        }

        static TestDatabase start() {
            String externalUrl = System.getenv("TEST_DB_URL");
            if (externalUrl != null && !externalUrl.isBlank()) {
                return fromExternalUrl(externalUrl,
                        envOrDefault("TEST_DB_USERNAME", "library"),
                        envOrDefault("TEST_DB_PASSWORD", DEFAULT_PASSWORD));
            }
            try {
                org.testcontainers.containers.MySQLContainer<?> container =
                        new org.testcontainers.containers.MySQLContainer<>("mysql:8.0.45")
                                .withDatabaseName("library_test")
                                .withUsername("library")
                                .withPassword(DEFAULT_PASSWORD);
                container.start();
                Runtime.getRuntime().addShutdownHook(new Thread(container::stop));
                return new TestDatabase(container.getJdbcUrl(), container.getUsername(), container.getPassword());
            } catch (RuntimeException ex) {
                throw new IllegalStateException(
                        "Integration tests need Docker (Testcontainers) or TEST_DB_URL pointing at a MySQL 8 server "
                                + "with a user allowed to create databases", ex);
            }
        }

        private static TestDatabase fromExternalUrl(String inputUrl, String username, String password) {
            try (Connection connection = DriverManager.getConnection(inputUrl, username, password);
                 Statement statement = connection.createStatement()) {
                String catalog = connection.getCatalog();
                java.util.List<String> tables;
                try (java.sql.ResultSet rs = statement.executeQuery(
                        "select table_name from information_schema.tables where table_schema = '" + catalog + "'")) {
                    tables = new java.util.ArrayList<>();
                    while (rs.next()) {
                        tables.add(rs.getString(1));
                    }
                }
                statement.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String table : tables) {
                    statement.execute("DROP TABLE IF EXISTS `" + table.replace("`", "``") + "`");
                }
                statement.execute("SET FOREIGN_KEY_CHECKS = 1");
            } catch (Exception ex) {
                throw new IllegalStateException("Could not reset test schema via TEST_DB_URL " + inputUrl, ex);
            }
            return new TestDatabase(inputUrl, username, password);
        }

        private static String envOrDefault(String name, String fallback) {
            String value = System.getenv(name);
            return value == null || value.isBlank() ? fallback : value;
        }
    }
}
