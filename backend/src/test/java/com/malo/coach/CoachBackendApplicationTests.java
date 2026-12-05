package com.malo.coach;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class CoachBackendApplicationTests {

	@Container
	static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	@DynamicPropertySource
	static void configureDatabase(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", postgres::getJdbcUrl);
		registry.add("spring.datasource.username", postgres::getUsername);
		registry.add("spring.datasource.password", postgres::getPassword);
		registry.add("spring.flyway.url", postgres::getJdbcUrl);
		registry.add("spring.flyway.user", postgres::getUsername);
		registry.add("spring.flyway.password", postgres::getPassword);
	}

	@Test
	void contextLoads(@Autowired DataSource dataSource, @Autowired Flyway flyway) throws SQLException {
		assertUsesTestDatabase(dataSource, "Application");
		assertUsesTestDatabase(flyway.getConfiguration().getDataSource(), "Flyway");
		assertNotNull(flyway.info().current(), "Flyway must apply migrations to the test database");
	}

	private void assertUsesTestDatabase(DataSource dataSource, String component) throws SQLException {
		try (var connection = dataSource.getConnection()) {
			assertTrue(postgres.getJdbcUrl().equals(connection.getMetaData().getURL()),
					component + " must use the Testcontainers database");
		}
	}
}
