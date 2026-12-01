package com.example.environment;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 🧩 Spring Data JDBC entity stored in APP_USERS:
 * Works identically against both H2 MODE=PostgreSQL and MODE=Oracle because
 * MultiDatasourceEnvironmentPostProcessor maps a single active datasource onto spring.datasource.*.
 */
@Table("APP_USERS")
public record AppUserEntity(
        @Id @Column("ID") Long id,
        @Column("USERNAME") String username,
        @Column("ROLE") String role
) {
    public AppUserEntity(String username, String role) {
        this(null, username, role);
    }
}
