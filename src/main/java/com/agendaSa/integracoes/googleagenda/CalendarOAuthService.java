package com.agendaSa.integracoes.googleagenda;

import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.shared.security.UsuarioAtual;

import jakarta.servlet.http.HttpSession;

import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

@Service
public class CalendarOAuthService {
    public static final String SCOPE = "https://www.googleapis.com/auth/calendar.events.owned";
    private static final String SESSION = "agendaSaCalendarConsent";
    private final GoogleAgendaConfig.Properties config;
    private final GoogleGateway google;
    private final CalendarStore store;
    private final CalendarCrypto crypto;
    private final UsuarioAtual atual;
    private final Clock clock;
    private JwtDecoder decoder;

    public CalendarOAuthService(
            GoogleAgendaConfig.Properties c,
            GoogleGateway g,
            CalendarStore s,
            CalendarCrypto cr,
            UsuarioAtual a,
            Clock clock) {
        config = c;
        google = g;
        store = s;
        crypto = cr;
        atual = a;
        this.clock = clock;
    }

    record Consent(
            String state,
            String nonce,
            String verifier,
            long user,
            String sub,
            long generation,
            Instant expires)
            implements java.io.Serializable {}

    public String iniciar(HttpSession session) {
        exigir();
        var u = atual.exigir(Perfil.PACIENTE);
        var c = store.conexao(u.getId());
        var consent =
                new Consent(
                        random(),
                        random(),
                        random(),
                        u.getId(),
                        u.getGoogleSub(),
                        c == null ? 0 : c.geracao(),
                        clock.instant().plusSeconds(600));
        synchronized (session) {
            session.setAttribute(SESSION, consent);
        }
        String challenge;
        try {
            challenge =
                    Base64.getUrlEncoder()
                            .withoutPadding()
                            .encodeToString(
                                    MessageDigest.getInstance("SHA-256")
                                            .digest(
                                                    consent.verifier()
                                                            .getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception e) {
            throw new IllegalStateException();
        }
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", config.clientId())
                .queryParam("redirect_uri", config.redirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", "openid " + SCOPE)
                .queryParam("state", consent.state())
                .queryParam("nonce", consent.nonce())
                .queryParam("code_challenge", challenge)
                .queryParam("code_challenge_method", "S256")
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .build()
                .encode()
                .toUriString();
    }

    public void concluir(HttpSession session, String state, String code, String error) {
        exigir();
        var u = atual.exigir(Perfil.PACIENTE);
        Consent consent;
        synchronized (session) {
            consent = (Consent) session.getAttribute(SESSION);
            session.removeAttribute(SESSION);
        }
        if (consent == null
                || state == null
                || !MessageDigest.isEqual(
                        consent.state().getBytes(StandardCharsets.UTF_8),
                        state.getBytes(StandardCharsets.UTF_8))
                || !consent.expires().isAfter(clock.instant())
                || consent.user() != u.getId()
                || !consent.sub().equals(u.getGoogleSub()))
            throw new GoogleFalha("consentimento_invalido", true);
        if (error != null || code == null) throw new GoogleFalha("consentimento_cancelado", true);
        store.exclusivo(
                u.getId(),
                () -> {
                    var old = store.conexao(u.getId());
                    if ((old == null ? 0 : old.geracao()) != consent.generation())
                        throw new GoogleFalha("consentimento_invalido", true);
                    var tokens = google.trocarCodigo(code, consent.verifier());
                    Jwt id;
                    try {
                        id = decoder().decode(texto(tokens, "id_token"));
                    } catch (Exception ex) {
                        throw new GoogleFalha("identidade_invalida", true);
                    }
                    if (!id.getAudience().contains(config.clientId())
                            || !consent.nonce().equals(id.getClaimAsString("nonce"))
                            || !u.getGoogleSub().equals(id.getSubject())
                            || ((id.getAudience().size() > 1 || id.hasClaim("azp"))
                                    && !config.clientId().equals(id.getClaimAsString("azp"))))
                        throw new GoogleFalha("conta_google_diferente", true);
                    String scope = texto(tokens, "scope");
                    if (scope == null || !Arrays.asList(scope.split(" ")).contains(SCOPE))
                        throw new GoogleFalha("escopo_nao_autorizado", true);
                    String refresh = texto(tokens, "refresh_token");
                    if (refresh == null
                            && old != null
                            && old.refresh() != null
                            && config.clientId().equals(old.clienteId())
                            && u.getGoogleSub().equals(old.sub()))
                        refresh = crypto.decrypt(u.getId(), old.refresh());
                    if (refresh == null || refresh.isBlank())
                        throw new GoogleFalha("reconexao_necessaria", true);
                    store.conectar(
                            u.getId(),
                            u.getGoogleSub(),
                            config.clientId(),
                            crypto.encrypt(u.getId(), refresh));
                    return null;
                });
    }

    synchronized JwtDecoder decoder() {
        if (decoder == null) {
            var d =
                    NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                            .build();
            d.setJwtValidator(JwtValidators.createDefaultWithIssuer("https://accounts.google.com"));
            decoder = d;
        }
        return decoder;
    }

    public Map<String, Object> status() {
        var u = atual.exigir(Perfil.PACIENTE);
        var c = store.conexao(u.getId());
        boolean incompatible =
                c != null && c.conectado() && !config.clientId().equals(c.clienteId());
        boolean connected = config.enabled() && c != null && c.conectado() && !incompatible;
        return Map.of(
                "disponivel",
                config.enabled(),
                "conectado",
                connected,
                "sincronizacaoAtiva",
                connected,
                "requerReconexao",
                c != null && (c.requerReconexao() || incompatible),
                "falhas",
                store.falhas(u.getId()));
    }

    public void desconectar() {
        exigir();
        var u = atual.exigir(Perfil.PACIENTE);
        store.exclusivo(
                u.getId(),
                () -> {
                    var c = store.conexao(u.getId());
                    store.desconectar(u.getId());
                    String refresh = null;
                    if (c != null && c.refresh() != null && config.clientId().equals(c.clienteId()))
                        try {
                            refresh = crypto.decrypt(u.getId(), c.refresh());
                        } catch (com.agendaSa.shared.crypto.DadosProtegidosException ignored) {
                        }
                    if (refresh != null)
                        try {
                            google.revogar(refresh);
                        } catch (GoogleFalha ignored) {
                        }
                    return null;
                });
    }

    public void reprocessar() {
        exigir();
        var u = atual.exigir(Perfil.PACIENTE);
        var c = store.conexao(u.getId());
        if (c == null || !c.conectado() || !config.clientId().equals(c.clienteId()))
            throw new GoogleFalha("reconexao_necessaria", true);
        store.reprocessar(u.getId());
    }

    private void exigir() {
        if (!config.enabled()) throw new GoogleFalha("integracao_desabilitada", true);
    }

    public String retorno(String codigo) {
        return UriComponentsBuilder.fromUriString(config.returnUri())
                .replaceQueryParam("google_agenda", codigo)
                .build()
                .toUriString();
    }

    private String random() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String texto(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof String s && !s.isBlank() ? s : null;
    }
}
