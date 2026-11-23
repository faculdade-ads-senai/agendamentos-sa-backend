package com.agendaSa.agendas.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
public class OcupacaoAgendaRepository {
    private final JdbcTemplate jdbcTemplate;

    public OcupacaoAgendaRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record PeriodoOcupado(OffsetDateTime inicio, OffsetDateTime fim) {}

    public List<PeriodoOcupado> buscarConsultasAgendadasNoPeriodo(
            Long medicoId, OffsetDateTime inicio, OffsetDateTime fim) {
        return buscarConsultasAgendadasNoPeriodo(medicoId, inicio, fim, null);
    }

    public List<PeriodoOcupado> buscarConsultasAgendadasNoPeriodo(
            Long medicoId, OffsetDateTime inicio, OffsetDateTime fim, Long excluirId) {
        return jdbcTemplate.query(
                """
                SELECT inicio, fim FROM agendamento
                WHERE medico_id = ? AND status = 'AGENDADA'
                  AND inicio < ? AND fim > ?
                AND (?::bigint IS NULL OR id <> ?)
                ORDER BY inicio
                """,
                (resultado, numeroLinha) ->
                        new PeriodoOcupado(
                                resultado.getObject("inicio", OffsetDateTime.class),
                                resultado.getObject("fim", OffsetDateTime.class)),
                medicoId,
                fim,
                inicio,
                excluirId,
                excluirId);
    }

    public boolean existeConsultaAgendadaNoPeriodo(
            Long medicoId, OffsetDateTime inicio, OffsetDateTime fim) {
        Boolean existe =
                jdbcTemplate.queryForObject(
                        """
                        SELECT EXISTS (SELECT 1 FROM agendamento
                        WHERE medico_id = ? AND status = 'AGENDADA'
                          AND inicio < ? AND fim > ?)
                        """,
                        Boolean.class,
                        medicoId,
                        fim,
                        inicio);
        return Boolean.TRUE.equals(existe);
    }
}
