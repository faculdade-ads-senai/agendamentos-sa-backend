package com.agendaSa.agendas.mapper;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.model.*;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AgendaMapper {
    public AgendaMedicoResponse agenda(Long medicoId, List<AgendaMedico> janelas) {
        return new AgendaMedicoResponse(
                medicoId,
                janelas.stream()
                        .map(
                                janela ->
                                        new AgendaItemResponse(
                                                janela.getDiaSemana(),
                                                janela.getHoraInicio(),
                                                janela.getHoraFim(),
                                                janela.getDuracaoMinutos()))
                        .toList());
    }

    public BloqueioAgendaResponse bloqueio(BloqueioAgenda bloqueio) {
        return new BloqueioAgendaResponse(
                bloqueio.getId(),
                bloqueio.getMedico().getId(),
                bloqueio.getInicio(),
                bloqueio.getFim(),
                bloqueio.getMotivo(),
                bloqueio.isAtivo());
    }
}
