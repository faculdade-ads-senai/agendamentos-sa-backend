package com.agendaSa.integracoes.googleagenda;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.*;

import javax.sql.DataSource;

@Repository
public class CalendarStore {
    private final JdbcTemplate jdbc;
    private final DataSource ds;

    public CalendarStore(JdbcTemplate j, DataSource d) {
        jdbc = j;
        ds = d;
    }

    public record Conexao(
            long usuarioId,
            boolean conectado,
            boolean requerReconexao,
            String refresh,
            long geracao,
            OffsetDateTime autorizadoEm,
            String clienteId,
            String sub) {}

    public record Vinculo(
            long consultaId, long usuarioId, String eventoId, String estado, long versao) {}

    public Conexao conexao(long id) {
        var r =
                jdbc.query(
                        "SELECT * FROM google_agenda_conexao WHERE usuario_id=?",
                        (rs, n) ->
                                new Conexao(
                                        id,
                                        rs.getBoolean("conectado"),
                                        rs.getBoolean("requer_reconexao"),
                                        rs.getString("refresh_criptografado"),
                                        rs.getLong("geracao"),
                                        rs.getObject("autorizado_em", OffsetDateTime.class),
                                        rs.getString("cliente_id"),
                                        rs.getString("google_sub")),
                        id);
        return r.isEmpty() ? null : r.getFirst();
    }

    public Vinculo vinculo(long id) {
        var r =
                jdbc.query(
                        "SELECT * FROM google_agenda_evento WHERE agendamento_id=?",
                        (rs, n) ->
                                new Vinculo(
                                        id,
                                        rs.getLong("usuario_id"),
                                        rs.getString("evento_google_id"),
                                        rs.getString("estado"),
                                        rs.getLong("ultima_versao")),
                        id);
        return r.isEmpty() ? null : r.getFirst();
    }

    public void conectar(long id, String sub, String client, String refresh) {
        jdbc.update(
                """
INSERT INTO google_agenda_conexao(usuario_id,conectado,refresh_criptografado,geracao,autorizado_em,cliente_id,google_sub)
VALUES (?,TRUE,?,1,CURRENT_TIMESTAMP,?,?) ON CONFLICT(usuario_id) DO UPDATE SET conectado=TRUE,requer_reconexao=FALSE,refresh_criptografado=excluded.refresh_criptografado,geracao=google_agenda_conexao.geracao+1,autorizado_em=CURRENT_TIMESTAMP,desconectado_em=NULL,ultima_falha=NULL,cliente_id=excluded.cliente_id,google_sub=excluded.google_sub
""",
                id,
                refresh,
                client,
                sub);
    }

    public void refresh(long id, String value) {
        jdbc.update(
                "UPDATE google_agenda_conexao SET refresh_criptografado=? WHERE usuario_id=? AND"
                        + " conectado",
                value,
                id);
    }

    public void reconectar(long id) {
        jdbc.update(
                "UPDATE google_agenda_conexao SET"
                    + " conectado=FALSE,requer_reconexao=TRUE,refresh_criptografado=NULL,ultima_falha='reconexao_necessaria',geracao=geracao+1"
                    + " WHERE usuario_id=?",
                id);
    }

    public void desconectar(long id) {
        jdbc.update(
                "INSERT INTO google_agenda_conexao(usuario_id,geracao,desconectado_em) VALUES"
                    + " (?,1,CURRENT_TIMESTAMP) ON CONFLICT(usuario_id) DO UPDATE SET"
                    + " conectado=FALSE,requer_reconexao=FALSE,refresh_criptografado=NULL,geracao=google_agenda_conexao.geracao+1,desconectado_em=CURRENT_TIMESTAMP",
                id);
    }

    public Vinculo garantirVinculo(long consulta, long user) {
        jdbc.update(
                "INSERT INTO google_agenda_evento(agendamento_id,usuario_id,evento_google_id)"
                        + " VALUES (?,?,?) ON CONFLICT(agendamento_id) DO NOTHING",
                consulta,
                user,
                novoId());
        var v = vinculo(consulta);
        if (v.usuarioId() != user) throw new GoogleFalha("vinculo_invalido", true);
        return v;
    }

    public Vinculo novaEncarnacao(Vinculo v) {
        jdbc.update(
                "UPDATE google_agenda_evento SET"
                        + " evento_google_id=?,estado='PENDENTE',ultima_versao=-1 WHERE"
                        + " agendamento_id=?",
                novoId(),
                v.consultaId());
        return vinculo(v.consultaId());
    }

    private String novoId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public void sucesso(Vinculo v, long versao, String estado) {
        jdbc.update(
                "UPDATE google_agenda_evento SET"
                    + " estado=?,ultima_versao=?,sincronizado_em=CURRENT_TIMESTAMP,ultimo_erro=NULL,tentativas=tentativas+1"
                    + " WHERE agendamento_id=? AND evento_google_id=?",
                estado,
                versao,
                v.consultaId(),
                v.eventoId());
    }

    public void falha(Vinculo v, String codigo) {
        jdbc.update(
                "UPDATE google_agenda_evento SET"
                        + " estado='FALHA',ultimo_erro=?,tentativas=tentativas+1 WHERE"
                        + " agendamento_id=?",
                codigo,
                v.consultaId());
    }

    public long falhas(long user) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM outbox_entrega d JOIN outbox_evento e ON e.id=d.evento_id"
                        + " JOIN agendamento a ON a.id=e.referencia_id WHERE a.paciente_id=? AND"
                        + " d.consumidor='GOOGLE_AGENDA' AND d.status='FALHA'",
                Long.class,
                user);
    }

    public void reprocessar(long user) {
        jdbc.update(
                "UPDATE outbox_entrega d SET"
                    + " status='PENDENTE',tentativas=0,proxima_tentativa_em=CURRENT_TIMESTAMP,ultimo_erro=NULL"
                    + " FROM outbox_evento e JOIN agendamento a ON a.id=e.referencia_id WHERE"
                    + " d.evento_id=e.id AND d.consumidor='GOOGLE_AGENDA' AND d.status='FALHA' AND"
                    + " a.paciente_id=?",
                user);
    }

    /**
     * Lock de sessao PostgreSQL, sem transacao longa durante HTTP. Compartilhado por callback, sync
     * e disconnect.
     */
    public <T> T exclusivo(long user, java.util.function.Supplier<T> action) {
        try (var c = ds.getConnection();
                var lock = c.prepareStatement("SELECT pg_try_advisory_lock(?)");
                var unlock = c.prepareStatement("SELECT pg_advisory_unlock(?)")) {
            if (!c.getAutoCommit()) c.setAutoCommit(true);
            lock.setLong(1, -user);
            try (var r = lock.executeQuery()) {
                r.next();
                if (!r.getBoolean(1)) throw new GoogleFalha("integracao_ocupada", false);
            }
            try {
                return action.get();
            } finally {
                unlock.setLong(1, -user);
                unlock.execute();
            }
        } catch (java.sql.SQLException e) {
            throw new GoogleFalha("integracao_indisponivel", false);
        }
    }
}
