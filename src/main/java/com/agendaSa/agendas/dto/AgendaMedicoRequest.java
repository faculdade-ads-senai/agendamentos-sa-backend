package com.agendaSa.agendas.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AgendaMedicoRequest(@NotNull List<@NotNull @Valid AgendaItemRequest> janelas) {}
