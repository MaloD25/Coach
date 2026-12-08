package com.malo.coach.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactories;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Keeps the test database alive through Spring datasource shutdown. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ContextCustomizerFactories(IsolatedPostgres.Factory.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public @interface IsolatedPostgres {
    class Factory implements ContextCustomizerFactory {
        @Override
        public ContextCustomizer createContextCustomizer(Class<?> testClass,
                List<ContextConfigurationAttributes> configAttributes) {
            return new DatabaseContext(testClass);
        }
    }

    // The test class is part of the cache key, preserving the previous isolation per fixture.
    record DatabaseContext(Class<?> fixture) implements ContextCustomizer {
        private static final String CONTAINER = "isolatedTestPostgres";

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration configuration) {
            var factory = (DefaultListableBeanFactory) context.getBeanFactory();
            var postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            factory.registerSingleton(CONTAINER, postgres);
            factory.registerDisposableBean(CONTAINER, postgres::stop);
            factory.registerDependentBean(CONTAINER, "dataSource");
            factory.registerDependentBean(CONTAINER, "flyway");
            TestPropertyValues.of(
                    "spring.datasource.url=" + postgres.getJdbcUrl(),
                    "spring.datasource.username=" + postgres.getUsername(),
                    "spring.datasource.password=" + postgres.getPassword(),
                    "spring.flyway.url=" + postgres.getJdbcUrl(),
                    "spring.flyway.user=" + postgres.getUsername(),
                    "spring.flyway.password=" + postgres.getPassword()
            ).applyTo(context);
        }
    }
}
