package com.agendaSa.outbox;

import com.agendaSa.agendamentos.model.Agendamento;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class OutboxService {
    private final JdbcTemplate jdbc;
    private final com.agendaSa.shared.crypto.DadosCryptoService crypto;

    public OutboxService(JdbcTemplate j, com.agendaSa.shared.crypto.DadosCryptoService c) {
        jdbc = j;
        crypto = c;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Agendamento a, String tipo, long ator) {
        registrar(a.getId(), a.getVersao(), tipo, ator);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Agendamento a, String tipo, long ator, String motivo) {
        registrar(a, tipo, ator);
        if (motivo != null && !motivo.isBlank())
            jdbc.update(
                    "UPDATE outbox_evento SET motivo_criptografado=? WHERE referencia_id=? AND"
                            + " versao=? AND tipo=?",
                    crypto.encrypt(a.getId(), "outbox-motivo", motivo.strip()),
                    a.getId(),
                    a.getVersao(),
                    tipo);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(long consulta, long versao, String tipo, Long ator) {
        Long id =
                jdbc.queryForObject(
                        "INSERT INTO outbox_evento(tipo,referencia_id,versao,ator_id) VALUES"
                                + " (?,?,?,?) ON CONFLICT(referencia_id,versao,tipo) DO UPDATE SET"
                                + " tipo=excluded.tipo RETURNING id",
                        Long.class,
                        tipo,
                        consulta,
                        versao,
                        ator);
        jdbc.update(
                "INSERT INTO outbox_entrega(evento_id,consumidor) VALUES (?,'NOTIFICACAO') ON"
                        + " CONFLICT DO NOTHING",
                id);
        if (!tipo.equals("LEMBRETE"))
            jdbc.update(
                    "INSERT INTO outbox_entrega(evento_id,consumidor) VALUES (?,'GOOGLE_AGENDA') ON"
                            + " CONFLICT DO NOTHING",
                    id);
    }
}
