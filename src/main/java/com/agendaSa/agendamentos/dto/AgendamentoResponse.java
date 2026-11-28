package com.agendaSa.agendamentos.dto;

import com.agendaSa.agendamentos.model.*;
import com.agendaSa.shared.dto.HistoricoAcao;

import java.time.OffsetDateTime;
import java.util.List;

public record AgendamentoResponse(
        long id,
        Paciente paciente,
        Medico medico,
        OffsetDateTime inicio,
        OffsetDateTime fim,
        StatusAgendamento status,
        String motivoCancelamento,
        OffsetDateTime canceladoEm,
        OffsetDateTime criadoEm,
        OffsetDateTime atualizadoEm,
        List<HistoricoAcao> historico) {
    public record Paciente(long id, String nome) {}

    public record Medico(long id, String nome, String especialidade) {}

    public static AgendamentoResponse from(Agendamento a, List<HistoricoAcao> historico) {
        var m = a.getMedico();
        return new AgendamentoResponse(
                a.getId(),
                new Paciente(a.getPaciente().getId(), a.getPaciente().getNome()),
                new Medico(
                        m.getId(),
                        m.getUsuario() == null ? m.getNome() : m.getUsuario().getNome(),
                        m.getEspecialidade()),
                a.getInicio(),
                a.getFim(),
                a.getStatus(),
                a.getMotivoCancelamento(),
                a.getCanceladoEm(),
                a.getCriadoEm(),
                a.getAtualizadoEm(),
                historico);
    }
}
