package com.agendaSa.agendas.dto;

import java.time.OffsetDateTime;

public record HorarioDisponivelResponse(OffsetDateTime inicio, OffsetDateTime fim) {
}
