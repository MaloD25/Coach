package com.malo.coach;

import com.malo.coach.support.IsolatedPostgres;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@IsolatedPostgres
class CoachBackendApplicationTests {

    @Autowired
    private PostgreSQLContainer postgres;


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
