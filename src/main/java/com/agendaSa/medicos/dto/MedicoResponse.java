package com.agendaSa.medicos.dto;

public record MedicoResponse(
        Long id,
        Long usuarioId,
        String nome,
        String crm,
        String ufCrm,
        String especialidade,
        boolean ativo) {
}
