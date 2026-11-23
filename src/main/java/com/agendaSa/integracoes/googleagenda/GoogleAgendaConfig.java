package com.agendaSa.integracoes.googleagenda;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GoogleAgendaConfig.Properties.class)
public class GoogleAgendaConfig {
    @ConfigurationProperties("app.google-agenda")
    public record Properties(
            boolean enabled,
            String clientId,
            String clientSecret,
            String redirectUri,
            String returnUri,
            String encryptionKey,
            String keyVersion,
            String previousKeys,
            String location) {
        public Properties {
            if (enabled
                    && (vazio(clientId)
                            || vazio(clientSecret)
                            || vazio(redirectUri)
                            || vazio(returnUri)))
                throw new IllegalStateException(
                        "Configure o cliente OAuth independente do Google Agenda");
            if (enabled) {
                for (String uri : new String[] {redirectUri, returnUri}) {
                    var u = java.net.URI.create(uri);
                    if (!"https".equals(u.getScheme())
                            && !("http".equals(u.getScheme())
                                    && java.util.Set.of("localhost", "127.0.0.1")
                                            .contains(u.getHost())))
                        throw new IllegalStateException(
                                "Google Agenda requer HTTPS fora do ambiente local");
                }
            }
        }

        private static boolean vazio(String s) {
            return s == null || s.isBlank();
        }

        @Override
        public String toString() {
            return "GoogleAgendaProperties[protegido]";
        }
    }
}
