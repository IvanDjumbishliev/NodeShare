package com.nodeshare.infrastructure.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the shared UTC {@link Clock} bean for deterministic time handling across services and JWT tokens.
 */
@Configuration
public class ClockConfig {

    public ClockConfig() {
    }

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
