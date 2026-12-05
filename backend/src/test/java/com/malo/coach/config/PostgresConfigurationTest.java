package com.malo.coach.config;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

class PostgresConfigurationTest {

    @ParameterizedTest
    @MethodSource("invalidConnectionProperties")
    void rejectsMissingOrBlankConnectionPropertiesBeforeCreatingBeans(
            String variable, String property, String invalidValue) {
        Map<String, Object> variables = new HashMap<>(Map.of(
                "SPRING_DATASOURCE_URL", "jdbc:postgresql://unused.invalid/coach_test",
                "SPRING_DATASOURCE_USERNAME", "fake_user",
                "SPRING_DATASOURCE_PASSWORD", "fake_password"));
        if (invalidValue == null) {
            variables.remove(variable);
        } else {
            variables.put(variable, invalidValue);
        }

        new ApplicationContextRunner()
                .withUserConfiguration(PostgresConfiguration.class)
                .withInitializer(context -> {
                    var sources = context.getEnvironment().getPropertySources();
                    sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    String sourceName = StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
                    sources.replace(sourceName, new SystemEnvironmentPropertySource(sourceName, variables));
                })
                .withBean("connectionAttempt", Object.class,
                        () -> fail("Configuration must be validated before creating application beans"))
                .run(context -> assertThat(context.getStartupFailure())
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage("Missing or blank PostgreSQL configuration: " + property));
    }

    private static Stream<Arguments> invalidConnectionProperties() {
        return Stream.of(
                new String[]{"SPRING_DATASOURCE_URL", "spring.datasource.url"},
                new String[]{"SPRING_DATASOURCE_USERNAME", "spring.datasource.username"},
                new String[]{"SPRING_DATASOURCE_PASSWORD", "spring.datasource.password"}
        ).flatMap(property -> Stream.of(null, "", "   ")
                .map(value -> Arguments.of(property[0], property[1], value)));
    }
}
