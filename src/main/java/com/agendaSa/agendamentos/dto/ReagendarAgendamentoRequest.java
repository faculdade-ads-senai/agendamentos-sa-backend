package com.agendaSa.agendamentos.dto;

import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;

public record ReagendarAgendamentoRequest(
        @NotNull OffsetDateTime inicio, @Size(max = 255) String motivo) {
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void desconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo nao permitido");
    }
}
