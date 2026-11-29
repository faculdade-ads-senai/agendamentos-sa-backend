package com.agendaSa.auth.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class AuthFailureDiagnosticsTest {
    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach void capture() {
        logger = (Logger) LoggerFactory.getLogger(AuthFailureDiagnostics.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach void release() {
        logger.detachAppender(appender);
        appender.stop();
    }

    private String message() {
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getThrowableProxy()).isNull();
        return appender.list.getFirst().getFormattedMessage();
    }

    @Test void sessaoAusenteTemCodigoSemDetalhesDaExcecao() {
        AuthFailureDiagnostics.provider(new OAuth2AuthenticationException(
                new OAuth2Error("authorization_request_not_found", "state=fictitious-secret", "https://private.example")), false);
        assertThat(message()).isEqualTo("oidc_login_failed stage=provider code=authorization_request_not_found invitation_context=absent");
    }

    @Test void codigoDesconhecidoNuncaViraConteudoDeLog() {
        AuthFailureDiagnostics.provider(new OAuth2AuthenticationException(
                new OAuth2Error("fictitious@example.com\nstate=private")), true);
        assertThat(message()).isEqualTo("oidc_login_failed stage=provider code=other_oauth_error invitation_context=present");
    }

    @Test void rejeicaoLocalRegistraSomenteContextoDoConvite() {
        AuthFailureDiagnostics.local(new OAuth2AuthenticationException(new OAuth2Error("access_denied"), "fictitious@example.com"), true);
        assertThat(message()).isEqualTo("oidc_login_failed stage=identity code=access_denied invitation_context=present");
    }

    @Test void bancoRegistraSqlStateSemQueryOuValores() {
        AuthFailureDiagnostics.local(new DataIntegrityViolationException("private query", new SQLException("private identity", "23505")), true);
        assertThat(message()).isEqualTo("oidc_login_failed stage=database code=23505 invitation_context=present");
    }

    @Test void falhaGenericaNaoRegistraMensagemNemStackTrace() {
        AuthFailureDiagnostics.provider(new BadCredentialsException("private-token"), false);
        assertThat(message()).isEqualTo("oidc_login_failed stage=provider code=authentication_error invitation_context=absent");
    }
}
