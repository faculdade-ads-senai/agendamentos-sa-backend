package com.agendaSa.integracoes.googleagenda;

import com.agendaSa.outbox.Entrega;
import com.agendaSa.outbox.EntregaStore;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class CalendarSync {
    private final GoogleAgendaConfig.Properties config;
    private final GoogleGateway google;
    private final CalendarStore store;
    private final CalendarCrypto crypto;
    private final JdbcTemplate jdbc;
    private final EntregaStore entregas;
    private final Clock clock;

    public CalendarSync(
            GoogleAgendaConfig.Properties c,
            GoogleGateway g,
            CalendarStore s,
            CalendarCrypto cr,
            JdbcTemplate j,
            EntregaStore e,
            Clock clock) {
        this.clock = clock;
        config = c;
        google = g;
        store = s;
        crypto = cr;
        jdbc = j;
        entregas = e;
    }

    record Consulta(
            long id,
            long user,
            long versao,
            String status,
            OffsetDateTime inicio,
            OffsetDateTime fim) {}

    private Consulta consulta(long id) {
        return jdbc.queryForObject(
                "SELECT * FROM agendamento WHERE id=?",
                (r, n) ->
                        new Consulta(
                                id,
                                r.getLong("paciente_id"),
                                r.getLong("versao"),
                                r.getString("status"),
                                r.getObject("inicio", OffsetDateTime.class),
                                r.getObject("fim", OffsetDateTime.class)),
                id);
    }

    public void sincronizar(Entrega e) {
        if (!config.enabled()) return;
        var initial = consulta(e.consultaId());
        store.exclusivo(
                initial.user(),
                () -> {
                    if (!entregas.vigente(e)) return null;
                    var c = store.conexao(initial.user());
                    if (c == null || !c.conectado()) return null;
                    if (!config.clientId().equals(c.clienteId())) {
                        store.reconectar(c.usuarioId());
                        throw new GoogleFalha("reconexao_necessaria", true);
                    }
                    Boolean elegivel =
                            jdbc.queryForObject(
                                    "SELECT criado_em>=? FROM outbox_evento WHERE id=?",
                                    Boolean.class,
                                    c.autorizadoEm(),
                                    e.eventoId());
                    if (!Boolean.TRUE.equals(elegivel)) return null;
                    if (initial.status().equals("CANCELADA") && store.vinculo(initial.id()) == null)
                        return null;
                    String access;
                    try {
                        var tokens = google.renovar(crypto.decrypt(c.usuarioId(), c.refresh()));
                        access = CalendarOAuthService.texto(tokens, "access_token");
                        if (access == null) throw new GoogleFalha("reconexao_necessaria", true);
                        var scope = CalendarOAuthService.texto(tokens, "scope");
                        if (scope != null
                                && !Arrays.asList(scope.split(" "))
                                        .contains(CalendarOAuthService.SCOPE))
                            throw new GoogleFalha("reconexao_necessaria", true);
                        var refresh = CalendarOAuthService.texto(tokens, "refresh_token");
                        if (refresh != null)
                            store.refresh(c.usuarioId(), crypto.encrypt(c.usuarioId(), refresh));
                    } catch (GoogleFalha ex) {
                        if (ex.codigo().equals("reconexao_necessaria"))
                            store.reconectar(c.usuarioId());
                        throw ex;
                    }
                    for (int tentativa = 0; tentativa < 3; tentativa++) {
                        var a = consulta(e.consultaId());
                        var v = store.vinculo(a.id());
                        if (v == null
                                && (!a.status().equals("AGENDADA")
                                        || !a.inicio().isAfter(OffsetDateTime.now(clock))))
                            return null;
                        if (v == null) v = store.garantirVinculo(a.id(), a.user());
                        if (v.usuarioId() != c.usuarioId())
                            throw new GoogleFalha("vinculo_invalido", true);
                        try {
                            Map<String, Object> remote = google.evento(access, v.eventoId());
                            boolean apagado =
                                    remote == null || "cancelled".equals(remote.get("status"));
                            if (!apagado) verificar(remote, v);
                            if (a.status().equals("CANCELADA")) {
                                if (!apagado)
                                    google.excluir(
                                            access,
                                            v.eventoId(),
                                            CalendarOAuthService.texto(remote, "etag"));
                                store.sucesso(v, a.versao(), "REMOVIDO");
                            } else if (a.status().equals("AGENDADA")) {
                                if (apagado) {
                                    if (v.versao() >= 0 && v.versao() == a.versao()) return null;
                                    if (v.versao() >= 0 || remote != null)
                                        v = store.novaEncarnacao(v);
                                    var payload = payload(a, v);
                                    payload.put(
                                            "extendedProperties",
                                            Map.of("private", Map.of("agendaSa", v.eventoId())));
                                    payload.put("id", v.eventoId());
                                    payload.put("summary", "Consulta agendada — Agenda SA");
                                    if (config.location() != null && !config.location().isBlank())
                                        payload.put("location", config.location());
                                    google.criar(access, payload);
                                } else
                                    google.atualizar(
                                            access,
                                            v.eventoId(),
                                            CalendarOAuthService.texto(remote, "etag"),
                                            payload(a, v));
                                store.sucesso(v, a.versao(), "SINCRONIZADO");
                            }
                        } catch (GoogleFalha ex) {
                            store.falha(v, ex.codigo());
                            if (ex.codigo().equals("reconexao_necessaria"))
                                store.reconectar(c.usuarioId());
                            throw ex;
                        }
                        if (consulta(e.consultaId()).versao() == a.versao()) return null;
                    }
                    throw new GoogleFalha("consulta_alterada_durante_sync", false);
                });
    }

    private Map<String, Object> payload(Consulta a, CalendarStore.Vinculo v) {
        var m = new HashMap<String, Object>();
        m.put(
                "start",
                Map.of(
                        "dateTime", a.inicio().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                        "timeZone", "America/Sao_Paulo"));
        m.put(
                "end",
                Map.of(
                        "dateTime", a.fim().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                        "timeZone", "America/Sao_Paulo"));
        return m;
    }

    private void verificar(Map<String, Object> event, CalendarStore.Vinculo v) {
        Object ext = event.get("extendedProperties");
        if (!(ext instanceof Map<?, ?> m)
                || !(m.get("private") instanceof Map<?, ?> p)
                || !v.eventoId().equals(p.get("agendaSa")))
            throw new GoogleFalha("evento_nao_pertence_aplicacao", true);
    }
}
