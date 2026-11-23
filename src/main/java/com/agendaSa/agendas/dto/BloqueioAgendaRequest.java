package com.agendaSa.agendas.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;

public record BloqueioAgendaRequest(
        @NotNull OffsetDateTime inicio,
        @NotNull OffsetDateTime fim,
        @NotBlank @Size(max = 255) String motivo) {
    public BloqueioAgendaRequest {
        motivo = motivo == null ? null : motivo.strip();
    }

    @JsonAnySetter
    public void rejeitarCampo(String campo, Object valor) {
        throw new IllegalArgumentException("Campo desconhecido: " + campo);
    }
}
