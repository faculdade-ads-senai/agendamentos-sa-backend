package com.agendaSa.agendas.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

public record AgendaItemResponse(
        Short diaSemana,
        @JsonFormat(pattern = "HH:mm:ss") LocalTime horaInicio,
        @JsonFormat(pattern = "HH:mm:ss") LocalTime horaFim,
        Short duracaoMinutos) {}
