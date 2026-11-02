package com.agendaSa.agendas.dto;

import java.time.OffsetDateTime;

public record BloqueioAgendaResponse(
        Long id,
        Long medicoId,
        OffsetDateTime inicio,
        OffsetDateTime fim,
        String motivo,
        boolean ativo) {}
