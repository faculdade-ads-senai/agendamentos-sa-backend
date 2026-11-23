package com.agendaSa.agendamentos.dto;

import jakarta.validation.constraints.*;

public record CancelarAgendamentoRequest(@NotBlank @Size(max = 255) String motivo) {
    public CancelarAgendamentoRequest {
        motivo = motivo == null ? null : motivo.strip();
    }

    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void desconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo nao permitido");
    }
}
