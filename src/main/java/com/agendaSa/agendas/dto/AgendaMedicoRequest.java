package com.agendaSa.agendas.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AgendaMedicoRequest(@NotNull List<@NotNull @Valid AgendaItemRequest> janelas) {
    @JsonAnySetter
    public void rejeitarCampo(String campo, Object valor) {
        throw new IllegalArgumentException("Campo desconhecido: " + campo);
    }
}
