package com.ebank.account.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/**
 * Integration tests run against a real MySQL 8.4:
 * - Testcontainers (default, e.g. in CI), or
 * - an existing server when TEST_MYSQL_JDBC_BASE / TEST_MYSQL_USER / TEST_MYSQL_PASSWORD are set (env or repo .env).
 * Without either, the tests are SKIPPED (never reported as passed).
 */
public abstract class MySqlIntegrationTest {

    private static final String SCHEMA = "account_it";
    private static final Map<String, String> ENV = loadEnv();
    private static MySQLContainer<?> container;

    @BeforeAll
    static void requireDatabase() {
        Assumptions.assumeTrue(ENV.get("TEST_MYSQL_JDBC_BASE") != null || DockerClientFactory.instance().isDockerAvailable(),
                "No MySQL for integration tests: start Docker or set TEST_MYSQL_JDBC_BASE");
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        String base = ENV.get("TEST_MYSQL_JDBC_BASE");
        if (base != null) {
            registry.add("spring.datasource.url", () -> base + "/" + SCHEMA
                    + "?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC");
            registry.add("spring.datasource.username", () -> ENV.get("TEST_MYSQL_USER"));
            registry.add("spring.datasource.password", () -> ENV.get("TEST_MYSQL_PASSWORD"));
            return;
        }
        synchronized (MySqlIntegrationTest.class) {
            if (container == null) {
                container = new MySQLContainer<>("mysql:8.4").withDatabaseName(SCHEMA);
                container.start();
            }
        }
        registry.add("spring.datasource.url", container::getJdbcUrl);
        registry.add("spring.datasource.username", container::getUsername);
        registry.add("spring.datasource.password", container::getPassword);
    }

    /** Environment variables, falling back to the repository's .env file (2 levels above the module). */
    private static Map<String, String> loadEnv() {
        Map<String, String> values = new HashMap<>();
        Path dotenv = Path.of("../../.env");
        if (Files.exists(dotenv)) {
            try {
                for (String line : Files.readAllLines(dotenv)) {
                    int eq = line.indexOf('=');
                    if (!line.isBlank() && !line.startsWith("#") && eq > 0) {
                        values.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                    }
                }
            } catch (IOException ignored) {
                // fall back to real environment variables only
            }
        }
        for (String key : new String[] {"TEST_MYSQL_JDBC_BASE", "TEST_MYSQL_USER", "TEST_MYSQL_PASSWORD"}) {
            if (System.getenv(key) != null) {
                values.put(key, System.getenv(key));
            }
        }
        return values;
    }
}
