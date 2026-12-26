package com.example.project_management_backend.common.config;

import com.zaxxer.hikari.HikariDataSource;
import com.example.project_management_backend.common.resilience.CircuitBreaker;
import com.example.project_management_backend.common.resilience.GuardedDataSource;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
public class DatabaseConfig {

    /** Puts the circuit breaker around the connection pool that Spring Boot creates from spring.datasource.*. */
    @Bean
    static BeanPostProcessor databaseCircuitBreaker(Environment environment) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof HikariDataSource pool
                        ? new GuardedDataSource(pool, newBreaker(environment)) : bean;
            }
        };
    }

    private static CircuitBreaker newBreaker(Environment environment) {
        return new CircuitBreaker("database",
                environment.getRequiredProperty("app.circuit-breaker.database.max-failures", Integer.class),
                environment.getRequiredProperty("app.circuit-breaker.database.pause", Duration.class),
                Clock.systemUTC());
    }
}
