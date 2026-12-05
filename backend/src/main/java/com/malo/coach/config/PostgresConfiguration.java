package com.malo.coach.config;

import java.util.List;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
class PostgresConfiguration {

    @Bean
    static BeanFactoryPostProcessor requirePostgresConnectionProperties(Environment environment) {
        return beanFactory -> {
            var missingProperties = List.of(
                    "spring.datasource.url",
                    "spring.datasource.username",
                    "spring.datasource.password"
            ).stream()
                    .filter(property -> !StringUtils.hasText(environment.getProperty(property)))
                    .toList();

            if (!missingProperties.isEmpty()) {
                throw new IllegalStateException("Missing or blank PostgreSQL configuration: "
                        + String.join(", ", missingProperties));
            }
        };
    }
}
