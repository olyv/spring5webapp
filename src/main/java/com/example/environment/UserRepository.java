package com.example.environment;

import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;

import java.util.Optional;

/**
 * ✅ Single Spring Data repository backed by whichever DataSource was selected at startup:
 * Because MultiDatasourceEnvironmentPostProcessor exposes only one spring.datasource.*
 * configuration, Spring Boot creates a single DataSource and Spring Data binds this
 * single repository without NoUniqueBeanDefinitionException.
 */
public interface UserRepository extends ListCrudRepository<AppUserEntity, Long> {

    Optional<AppUserEntity> findByUsername(String username);

    /**
     * 🔄 Queries H2's metadata table to verify which compatibility MODE (PostgreSQL vs Oracle)
     * is active on the single DataSource backing this repository.
     */
    @Query("SELECT SETTING_VALUE FROM INFORMATION_SCHEMA.SETTINGS WHERE SETTING_NAME = 'MODE'")
    String findActiveDatabaseMode();
}
