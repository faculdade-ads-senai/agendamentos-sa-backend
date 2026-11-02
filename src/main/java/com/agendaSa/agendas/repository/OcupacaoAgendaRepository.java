package com.agendaSa.agendas.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
public class OcupacaoAgendaRepository {
    private final JdbcClient jdbc;

    public OcupacaoAgendaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Ocupacao(OffsetDateTime inicio, OffsetDateTime fim) {}

    public List<Ocupacao> buscar(Long medicoId, OffsetDateTime inicio, OffsetDateTime fim) {
        return jdbc.sql(
                        "select inicio, fim from agendamento where medico_id=:medicoId and"
                            + " status='AGENDADA' and inicio < :fim and fim > :inicio order by"
                            + " inicio")
                .param("medicoId", medicoId)
                .param("inicio", inicio)
                .param("fim", fim)
                .query(
                        (rs, n) ->
                                new Ocupacao(
                                        rs.getObject("inicio", OffsetDateTime.class),
                                        rs.getObject("fim", OffsetDateTime.class)))
                .list();
    }
}
