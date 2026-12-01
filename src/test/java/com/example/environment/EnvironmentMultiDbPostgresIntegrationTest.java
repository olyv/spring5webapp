package com.example.environment;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class EnvironmentMultiDbPostgresIntegrationTest {

    @Autowired
    ApplicationContext applicationContext;

    @Autowired
    DataSource dataSource;

    @Autowired
    UserRepository userRepository;

    @Autowired
    ConfigExportService configExportService;

    @Autowired
    Environment environment;

    @BeforeEach
    void cleanUsers() {
        userRepository.deleteAll();
    }

    @Test
    void selectsPostgresModeWithSingleDataSourceAndSingleUserRepository() {
        assertEquals(1, applicationContext.getBeansOfType(DataSource.class).size());
        assertEquals(1, applicationContext.getBeansOfType(UserRepository.class).size());

        HikariDataSource hikari = assertInstanceOf(HikariDataSource.class, dataSource);
        assertTrue(hikari.getJdbcUrl().contains("MODE=PostgreSQL"));
        assertEquals("pg_app_user", hikari.getUsername());
        // DataSource itself must receive the real unmasked credential during initialization.
        assertEquals("pg-super-secret-password", hikari.getPassword());

        assertEquals("PostgreSQL", userRepository.findActiveDatabaseMode());

        AppUserEntity saved = userRepository.save(new AppUserEntity("alice", "ADMIN"));
        assertNotNull(saved.id());
        AppUserEntity loaded = userRepository.findByUsername("alice").orElseThrow();
        assertEquals("ADMIN", loaded.role());
    }

    @Test
    void configExportServiceMasksPasswordAndSecretKeysWhilePrimaryEnvironmentStaysUnmasked() {
        assertEquals("pg-super-secret-password", environment.getProperty("spring.datasource.password"));

        assertEquals("postgres", configExportService.readProperty("app.datasource.active"));
        assertEquals("pg_app_user", configExportService.readProperty("spring.datasource.username"));
        assertEquals("https://config-audit.example.internal/ingest",
                configExportService.readProperty("app.export.endpoint"));

        assertEquals("******", configExportService.readProperty("spring.datasource.password"));
        assertEquals("******", configExportService.readProperty("app.datasource.postgres.password"));
        assertEquals("******", configExportService.readProperty("app.datasource.oracle.password"));
        assertEquals("******", configExportService.readProperty("app.export.api-secret"));

        Map<String, String> exported = configExportService.exportByPrefixes("app.", "spring.datasource.");
        assertEquals("******", exported.get("spring.datasource.password"));
        assertEquals("******", exported.get("app.datasource.postgres.password"));
        assertEquals("******", exported.get("app.datasource.oracle.password"));
        assertEquals("******", exported.get("app.export.api-secret"));
        assertEquals("pg_app_user", exported.get("spring.datasource.username"));
    }
}
