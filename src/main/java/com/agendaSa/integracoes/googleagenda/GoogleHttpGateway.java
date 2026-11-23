package com.agendaSa.integracoes.googleagenda;

import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.*;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;

@Component
public class GoogleHttpGateway implements GoogleGateway {
    private final GoogleAgendaConfig.Properties config;
    private final RestClient http;

    public GoogleHttpGateway(GoogleAgendaConfig.Properties p) {
        config = p;
        var factory =
                new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                                .connectTimeout(Duration.ofSeconds(5))
                                .followRedirects(HttpClient.Redirect.NEVER)
                                .build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        http = RestClient.builder().requestFactory(factory).build();
    }

    public Map<String, Object> trocarCodigo(String code, String verifier) {
        return token(
                Map.of(
                        "grant_type",
                        "authorization_code",
                        "code",
                        code,
                        "code_verifier",
                        verifier,
                        "redirect_uri",
                        config.redirectUri()));
    }

    public Map<String, Object> renovar(String refresh) {
        return token(Map.of("grant_type", "refresh_token", "refresh_token", refresh));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> token(Map<String, String> params) {
        var form = new LinkedMultiValueMap<String, String>();
        params.forEach(form::add);
        form.add("client_id", config.clientId());
        form.add("client_secret", config.clientSecret());
        Map<String, Object> resultado =
                executar(
                        () ->
                                http.post()
                                        .uri("https://oauth2.googleapis.com/token")
                                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                        .body(form)
                                        .retrieve()
                                        .body(Map.class),
                        true);
        if (resultado == null) throw new GoogleFalha("google_resposta_invalida", false);
        return resultado;
    }

    public void revogar(String refresh) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("token", refresh);
        executar(
                () -> {
                    http.post()
                            .uri("https://oauth2.googleapis.com/revoke")
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .body(form)
                            .retrieve()
                            .toBodilessEntity();
                    return null;
                },
                false);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> evento(String access, String id) {
        try {
            Map<String, Object> resultado =
                    executar(
                            () -> request(HttpMethod.GET, access, id).retrieve().body(Map.class),
                            false);
            if (resultado == null) throw new GoogleFalha("google_resposta_invalida", false);
            return resultado;
        } catch (GoogleFalha e) {
            if (e.codigo().equals("google_404") || e.codigo().equals("google_410")) return null;
            throw e;
        }
    }

    public void criar(String access, Map<String, Object> event) {
        executar(
                () -> {
                    request(HttpMethod.POST, access, null)
                            .body(event)
                            .retrieve()
                            .toBodilessEntity();
                    return null;
                },
                false);
    }

    public void atualizar(String access, String id, String etag, Map<String, Object> changes) {
        executar(
                () -> {
                    var r = request(HttpMethod.PATCH, access, id);
                    if (etag != null) r.header("If-Match", etag);
                    r.body(changes).retrieve().toBodilessEntity();
                    return null;
                },
                false);
    }

    public void excluir(String access, String id, String etag) {
        try {
            executar(
                    () -> {
                        var r = request(HttpMethod.DELETE, access, id);
                        if (etag != null) r.header("If-Match", etag);
                        r.retrieve().toBodilessEntity();
                        return null;
                    },
                    false);
        } catch (GoogleFalha e) {
            if (!e.codigo().equals("google_404") && !e.codigo().equals("google_410")) throw e;
        }
    }

    private RestClient.RequestBodySpec request(HttpMethod method, String access, String id) {
        return http.method(method)
                .uri(
                        "https://www.googleapis.com/calendar/v3/calendars/primary/events"
                                + (id == null ? "" : "/" + id))
                .header("Authorization", "Bearer " + access)
                .accept(MediaType.APPLICATION_JSON);
    }

    private <T> T executar(java.util.function.Supplier<T> action, boolean token) {
        try {
            return action.get();
        } catch (RestClientResponseException e) {
            int s = e.getStatusCode().value();
            boolean quota =
                    s == 403
                            && (e.getResponseBodyAsString().contains("rateLimitExceeded")
                                    || e.getResponseBodyAsString().contains("userRateLimitExceeded")
                                    || e.getResponseBodyAsString().contains("quotaExceeded"));
            long delay = 0;
            try {
                if (e.getResponseHeaders() != null)
                    delay = Long.parseLong(e.getResponseHeaders().getFirst("Retry-After"));
            } catch (Exception ignored) {
            }
            if ((!token && s == 401)
                    || (token && s == 400 && e.getResponseBodyAsString().contains("invalid_grant"))
                    || (s == 403
                            && e.getResponseBodyAsString().contains("insufficientPermissions")))
                throw new GoogleFalha("reconexao_necessaria", true);
            throw new GoogleFalha(
                    "google_" + s,
                    !(s == 408 || s == 409 || s == 412 || s == 429 || s >= 500 || quota),
                    Math.max(0, delay));
        } catch (RestClientException e) {
            throw new GoogleFalha("google_conexao", false);
        }
    }
}
