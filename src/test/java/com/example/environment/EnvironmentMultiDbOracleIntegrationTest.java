package com.example.environment;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "app.datasource.active=oracle")
class EnvironmentMultiDbOracleIntegrationTest {

    @Autowired
    ApplicationContext applicationContext;

    @Autowired
    DataSource dataSource;

    @Autowired
    UserRepository userRepository;

    @Autowired
    ConfigExportService configExportService;

    @BeforeEach
    void cleanUsers() {
        userRepository.deleteAll();
    }

    @Test
    void selectsOracleModeWhenActivePropertySwitchesToOracle() {
        assertEquals(1, applicationContext.getBeansOfType(DataSource.class).size());
        assertEquals(1, applicationContext.getBeansOfType(UserRepository.class).size());

        HikariDataSource hikari = assertInstanceOf(HikariDataSource.class, dataSource);
        assertTrue(hikari.getJdbcUrl().contains("MODE=Oracle"));
        assertEquals("ora_app_user", hikari.getUsername());
        assertEquals("ora-super-secret-password", hikari.getPassword());

        assertEquals("Oracle", userRepository.findActiveDatabaseMode());

        AppUserEntity saved = userRepository.save(new AppUserEntity("bob", "OPERATOR"));
        assertNotNull(saved.id());
        AppUserEntity loaded = userRepository.findByUsername("bob").orElseThrow();
        assertEquals("OPERATOR", loaded.role());
    }

    @Test
    void configExportServiceMasksOracleAndSecretProperties() {
        assertEquals("oracle", configExportService.readProperty("app.datasource.active"));
        assertEquals("ora_app_user", configExportService.readProperty("spring.datasource.username"));
        assertEquals("******", configExportService.readProperty("spring.datasource.password"));
        assertEquals("******", configExportService.readProperty("app.datasource.oracle.password"));
        assertEquals("******", configExportService.readProperty("app.export.api-secret"));
    }
}
