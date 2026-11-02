package com.agendaSa.agendas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record BloqueioAgendaRequest(
        @NotNull OffsetDateTime inicio,
        @NotNull OffsetDateTime fim,
        @NotBlank @Size(max = 255) String motivo) {}
