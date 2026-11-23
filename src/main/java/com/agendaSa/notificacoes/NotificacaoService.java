package com.agendaSa.notificacoes;

import com.agendaSa.outbox.*;
import com.agendaSa.shared.dto.Pagina;
import com.agendaSa.shared.security.UsuarioAtual;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;

@Service
public class NotificacaoService {
    private final JdbcTemplate jdbc;
    private final UsuarioAtual atual;
    private final OutboxService outbox;
    private final EntregaStore store;
    private final com.agendaSa.shared.crypto.DadosCryptoService crypto;

    public NotificacaoService(
            JdbcTemplate j,
            UsuarioAtual a,
            OutboxService o,
            EntregaStore s,
            com.agendaSa.shared.crypto.DadosCryptoService c) {
        jdbc = j;
        atual = a;
        outbox = o;
        store = s;
        crypto = c;
    }

    public record Notificacao(
            long id,
            long agendamentoId,
            String tipo,
            String canal,
            String status,
            String mensagem,
            OffsetDateTime criadaEm,
            OffsetDateTime enviadaEm,
            OffsetDateTime lidaEm) {}

    @Transactional(readOnly = true)
    public Pagina<Notificacao> minhas(int page, int size, boolean naoLidas) {
        long id = atual.obter().getId();
        String where = " WHERE usuario_id=?" + (naoLidas ? " AND lida_em IS NULL" : "");
        long total =
                jdbc.queryForObject("SELECT count(*) FROM notificacao" + where, Long.class, id);
        var lista =
                jdbc.query(
                        "SELECT * FROM notificacao"
                                + where
                                + " ORDER BY criada_em DESC,id DESC LIMIT ? OFFSET ?",
                        (r, n) ->
                                new Notificacao(
                                        r.getLong("id"),
                                        r.getLong("agendamento_id"),
                                        r.getString("tipo"),
                                        r.getString("canal"),
                                        r.getString("status"),
                                        r.getString("mensagem"),
                                        r.getObject("criada_em", OffsetDateTime.class),
                                        r.getObject("enviada_em", OffsetDateTime.class),
                                        r.getObject("lida_em", OffsetDateTime.class)),
                        id,
                        size,
                        (long) page * size);
        return new Pagina<>(lista, page, size, total, (int) ((total + size - 1) / size));
    }

    @Transactional
    public void ler(long id) {
        if (jdbc.update(
                        "UPDATE notificacao SET lida_em=COALESCE(lida_em,CURRENT_TIMESTAMP) WHERE"
                                + " id=? AND usuario_id=?",
                        id,
                        atual.obter().getId())
                != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notificacao nao encontrada");
    }

    @Transactional
    public void entregar(Entrega e) {
        if (!store.vigente(e)) return;
        String tipo =
                switch (e.tipo()) {
                    case "CONSULTA_AGENDADA" -> "CONFIRMACAO";
                    case "CONSULTA_REAGENDADA" -> "ALTERACAO";
                    case "CONSULTA_CANCELADA" -> "CANCELAMENTO";
                    default -> "LEMBRETE";
                };
        String mensagem =
                switch (tipo) {
                    case "CONFIRMACAO" -> "Consulta confirmada no Agenda SA.";
                    case "ALTERACAO" ->
                            "Horario da consulta alterado. Consulte os dados atualizados no Agenda"
                                    + " SA.";
                    case "CANCELAMENTO" -> "Consulta cancelada no Agenda SA.";
                    default ->
                            "Voce possui uma consulta nas proximas 24 horas. Consulte o Agenda SA.";
                };
        if (tipo.equals("ALTERACAO")) {
            String envelope =
                    jdbc.queryForObject(
                            "SELECT motivo_criptografado FROM outbox_evento WHERE id=?",
                            String.class,
                            e.eventoId());
            if (envelope != null)
                mensagem += " Motivo: " + crypto.decrypt(e.consultaId(), "outbox-motivo", envelope);
        }
        jdbc.update(
                """
INSERT INTO notificacao(usuario_id,agendamento_id,tipo,canal,status,mensagem,tentativas,enviada_em,evento_id)
SELECT destinatario, a.id,?,'SISTEMA','ENVIADA',?,1,CURRENT_TIMESTAMP,? FROM agendamento a JOIN medico m ON m.id=a.medico_id
CROSS JOIN LATERAL (SELECT a.paciente_id AS destinatario UNION SELECT m.usuario_id) d
WHERE a.id=? AND d.destinatario IS NOT NULL AND (?::bigint IS NULL OR d.destinatario<>?)
AND (?<>'LEMBRETE' OR (a.status='AGENDADA' AND a.versao=? AND a.inicio>CURRENT_TIMESTAMP))
ON CONFLICT(evento_id,usuario_id) WHERE evento_id IS NOT NULL DO NOTHING
""",
                tipo,
                mensagem,
                e.eventoId(),
                e.consultaId(),
                e.ator(),
                e.ator(),
                tipo,
                e.versao());
    }

    @Scheduled(fixedDelayString = "${app.outbox.reminder-interval-ms:60000}")
    @Transactional
    public void lembretes() {
        var consultas =
                jdbc.query(
                        "SELECT id,versao FROM agendamento WHERE status='AGENDADA' AND"
                            + " inicio>CURRENT_TIMESTAMP AND inicio<=CURRENT_TIMESTAMP+INTERVAL '24"
                            + " hours' AND NOT EXISTS(SELECT 1 FROM outbox_evento e WHERE"
                            + " e.referencia_id=agendamento.id AND e.versao=agendamento.versao AND"
                            + " e.tipo='LEMBRETE') ORDER BY inicio LIMIT 100",
                        (r, n) -> new long[] {r.getLong(1), r.getLong(2)});
        consultas.forEach(a -> outbox.registrar(a[0], a[1], "LEMBRETE", null));
    }
}
