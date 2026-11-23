package com.agendaSa.agendas.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;

import jakarta.validation.constraints.*;

import java.time.LocalTime;

public record AgendaItemRequest(
        @NotNull @Min(1) @Max(7) Short diaSemana,
        @NotNull @JsonFormat(pattern = "HH:mm[:ss]", lenient = OptBoolean.FALSE)
                LocalTime horaInicio,
        @NotNull @JsonFormat(pattern = "HH:mm[:ss]", lenient = OptBoolean.FALSE) LocalTime horaFim,
        @NotNull @Min(30) @Max(60) Short duracaoMinutos) {
    @JsonAnySetter
    public void rejeitarCampo(String campo, Object valor) {
        throw new IllegalArgumentException("Campo desconhecido: " + campo);
    }
}
