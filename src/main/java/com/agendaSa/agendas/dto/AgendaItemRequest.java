package com.agendaSa.agendas.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record AgendaItemRequest(
        @NotNull @Min(1) @Max(7) Short diaSemana,
        @NotNull LocalTime horaInicio,
        @NotNull LocalTime horaFim,
        @NotNull @Min(5) @Max(480) Short duracaoMinutos) {}
