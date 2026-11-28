package com.agendaSa.shared.dto;

import java.time.OffsetDateTime;

public record HistoricoAcao(String acao, Responsavel responsavel, OffsetDateTime ocorridoEm) {
    public record Responsavel(long id, String nome) {}

    public static Responsavel responsavel(Long id, String nome) {
        return id == null || nome == null ? null : new Responsavel(id, nome);
    }
}
