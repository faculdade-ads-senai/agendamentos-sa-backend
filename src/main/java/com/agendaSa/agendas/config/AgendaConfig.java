package com.agendaSa.agendas.config;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

import java.time.Clock;

@Configuration
@EnableMethodSecurity
public class AgendaConfig {
    @Bean
    public Clock agendaClock() {
        return Clock.systemUTC();
    }
}
