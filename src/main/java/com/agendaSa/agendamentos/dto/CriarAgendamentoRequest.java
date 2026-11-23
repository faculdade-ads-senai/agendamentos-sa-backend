package com.agendaSa.agendamentos.dto;

import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;

public record CriarAgendamentoRequest(
        @NotNull @Positive Long medicoId,
        @Positive Long pacienteId,
        @NotNull OffsetDateTime inicio) {
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void desconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo nao permitido");
    }
}
