package com.agendaSa.agendas.dto;

import java.util.List;

public record AgendaMedicoResponse(Long medicoId, List<AgendaItemResponse> janelas) {
}
