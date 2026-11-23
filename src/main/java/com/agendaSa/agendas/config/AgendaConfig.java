package com.agendaSa.agendas.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration(proxyBeanMethods = false)
public class AgendaConfig {
    @Bean
    public Clock agendaClock() {
        return Clock.system(ZoneId.of("America/Sao_Paulo"));
    }
}
