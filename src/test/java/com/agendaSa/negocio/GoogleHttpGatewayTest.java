package com.agendaSa.negocio;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.agendaSa.integracoes.googleagenda.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

class GoogleHttpGatewayTest {
    GoogleHttpGateway gateway;
    MockRestServiceServer server;

    @BeforeEach
    void setup() {
        var config =
                new GoogleAgendaConfig.Properties(
                        true,
                        "test-client",
                        "test-secret",
                        "http://localhost/callback",
                        "http://localhost",
                        null,
                        null,
                        null,
                        null);
        gateway = new GoogleHttpGateway(config);
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(gateway, "http", builder.build());
    }

    @AfterEach
    void verify() {
        server.verify();
    }

    @Test
    void trocaCodigoEnviaPkceEClienteDedicado() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(
                        content()
                                .string(
                                        org.hamcrest.Matchers.containsString(
                                                "code_verifier=verifier")))
                .andExpect(
                        content()
                                .string(
                                        org.hamcrest.Matchers.containsString(
                                                "client_id=test-client")))
                .andRespond(
                        withSuccess(
                                "{\"access_token\":\"fake\",\"refresh_token\":\"offline\"}",
                                MediaType.APPLICATION_JSON));
        assertThat(gateway.trocarCodigo("code", "verifier").get("refresh_token"))
                .isEqualTo("offline");
    }

    @Test
    void eventoInexistenteEDesconhecidoSanitizado() {
        server.expect(
                        requestTo(
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events/id123"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThat(gateway.evento("fake", "id123")).isNull();
    }

    @Test
    void exclusao410JaReconciliada() {
        server.expect(
                        requestTo(
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events/id123"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.GONE));
        assertThatCode(() -> gateway.excluir("fake", "id123", null)).doesNotThrowAnyException();
    }

    @Test
    void patchSomenteCamposEnviadosEIfMatch() {
        server.expect(
                        requestTo(
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events/id123"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(header("If-Match", "etag"))
                .andExpect(content().json("{\"start\":{\"dateTime\":\"2026-12-07T12:00:00Z\"}}"))
                .andRespond(withSuccess());
        gateway.atualizar(
                "fake",
                "id123",
                "etag",
                Map.of("start", Map.of("dateTime", "2026-12-07T12:00:00Z")));
    }

    @Test
    void falhaTemporariaRespeitaRetryAfter() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(
                        withStatus(HttpStatus.TOO_MANY_REQUESTS)
                                .header("Retry-After", "120")
                                .body("erro remoto sensivel"));
        assertThatThrownBy(() -> gateway.renovar("offline"))
                .isInstanceOfSatisfying(
                        GoogleFalha.class,
                        e -> {
                            assertThat(e.codigo()).isEqualTo("google_429");
                            assertThat(e.permanente()).isFalse();
                            assertThat(e.retryAfter()).isEqualTo(120);
                            assertThat(e.getMessage()).doesNotContain("sensivel");
                        });
    }

    @Test
    void invalidGrantRequerReconexao() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withBadRequest().body("{\"error\":\"invalid_grant\"}"));
        assertThatThrownBy(() -> gateway.renovar("offline"))
                .isInstanceOfSatisfying(
                        GoogleFalha.class,
                        e -> {
                            assertThat(e.codigo()).isEqualTo("reconexao_necessaria");
                            assertThat(e.permanente()).isTrue();
                        });
    }

    @Test
    void quota403Retentavel() {
        server.expect(
                        requestTo(
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events/id123"))
                .andRespond(
                        withStatus(HttpStatus.FORBIDDEN)
                                .body("{\"reason\":\"rateLimitExceeded\"}"));
        assertThatThrownBy(() -> gateway.evento("fake", "id123"))
                .isInstanceOfSatisfying(
                        GoogleFalha.class, e -> assertThat(e.permanente()).isFalse());
    }

    @Test
    void erroPermissaoNaoRepeteIndefinidamente() {
        server.expect(
                        requestTo(
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events/id123"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("{\"reason\":\"forbidden\"}"));
        assertThatThrownBy(() -> gateway.evento("fake", "id123"))
                .isInstanceOfSatisfying(
                        GoogleFalha.class, e -> assertThat(e.permanente()).isTrue());
    }

    @Test
    void clienteMalConfiguradoNaoEConfundidoComTokenRevogado() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withBadRequest().body("{\"error\":\"invalid_client\"}"));
        assertThatThrownBy(() -> gateway.renovar("offline"))
                .isInstanceOfSatisfying(
                        GoogleFalha.class, e -> assertThat(e.codigo()).isEqualTo("google_400"));
    }

    @Test
    void respostaVaziaNaoEInterpretadaComoEventoApagado() {
        server.expect(
                        requestTo(
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events/id123"))
                .andRespond(withSuccess());
        assertThatThrownBy(() -> gateway.evento("fake", "id123"))
                .isInstanceOfSatisfying(
                        GoogleFalha.class,
                        e -> assertThat(e.codigo()).isEqualTo("google_resposta_invalida"));
    }
}
