package com.agendaSa.outbox;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class EntregaStore {
    private final JdbcTemplate jdbc;

    public EntregaStore(JdbcTemplate j) {
        jdbc = j;
    }

    @Transactional
    public List<Entrega> reivindicar() {
        var dono = UUID.randomUUID();
        return jdbc.query(
                """
WITH candidatas AS (
SELECT d.id FROM outbox_entrega d JOIN outbox_evento e ON e.id=d.evento_id
WHERE ((d.status='PENDENTE' AND d.proxima_tentativa_em<=CURRENT_TIMESTAMP) OR (d.status='PROCESSANDO' AND d.lease_ate<CURRENT_TIMESTAMP))
AND NOT EXISTS (SELECT 1 FROM outbox_entrega anterior JOIN outbox_evento ae ON ae.id=anterior.evento_id
WHERE ae.referencia_id=e.referencia_id AND anterior.consumidor=d.consumidor AND anterior.id<d.id AND anterior.status IN ('PENDENTE','PROCESSANDO'))
ORDER BY d.id LIMIT 20 FOR UPDATE OF d SKIP LOCKED
), tomadas AS (
UPDATE outbox_entrega d SET status='PROCESSANDO',dono=?,lease_ate=CURRENT_TIMESTAMP+INTERVAL '2 minutes',tentativas=tentativas+1
FROM candidatas c WHERE d.id=c.id RETURNING d.*)
SELECT d.*,e.referencia_id,e.versao,e.tipo,e.ator_id FROM tomadas d JOIN outbox_evento e ON e.id=d.evento_id
""",
                (r, n) ->
                        new Entrega(
                                r.getLong("id"),
                                r.getLong("evento_id"),
                                r.getLong("referencia_id"),
                                r.getLong("versao"),
                                r.getString("tipo"),
                                r.getObject("ator_id", Long.class),
                                r.getString("consumidor"),
                                r.getInt("tentativas"),
                                r.getObject("dono", UUID.class)),
                dono);
    }

    public boolean vigente(Entrega e) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM outbox_entrega WHERE id=? AND"
                            + " status='PROCESSANDO' AND dono=? AND lease_ate>CURRENT_TIMESTAMP)",
                        Boolean.class,
                        e.id(),
                        e.dono()));
    }

    @Transactional
    public void concluir(Entrega e) {
        jdbc.update(
                "UPDATE outbox_entrega SET"
                    + " status='CONCLUIDA',processado_em=CURRENT_TIMESTAMP,dono=NULL,lease_ate=NULL,ultimo_erro=NULL"
                    + " WHERE id=? AND dono=? AND status='PROCESSANDO'",
                e.id(),
                e.dono());
    }

    @Transactional
    public void falhar(Entrega e, boolean permanente, String codigo, long retryAfter) {
        long segundos =
                Math.max(retryAfter, Math.min(3600, 5L << Math.min(10, e.tentativas() - 1)))
                        + new java.security.SecureRandom().nextInt(5);
        jdbc.update(
                "UPDATE outbox_entrega SET status=?,proxima_tentativa_em=CURRENT_TIMESTAMP+(? *"
                    + " INTERVAL '1 second'),ultimo_erro=?,dono=NULL,lease_ate=NULL WHERE id=? AND"
                    + " dono=? AND status='PROCESSANDO'",
                permanente || e.tentativas() >= 10 ? "FALHA" : "PENDENTE",
                segundos,
                codigo,
                e.id(),
                e.dono());
    }

    @Transactional
    public void reprocessar(long id) {
        if (jdbc.update(
                        "UPDATE outbox_entrega SET"
                            + " status='PENDENTE',tentativas=0,proxima_tentativa_em=CURRENT_TIMESTAMP,ultimo_erro=NULL"
                            + " WHERE id=? AND status='FALHA'",
                        id)
                != 1)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Entrega inexistente ou nao est? em falha terminal");
    }
}
