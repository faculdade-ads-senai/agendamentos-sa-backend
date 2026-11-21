package com.agendaSa.medicos.dto;

public record AtualizarMedicoRequest(
        String crm,
        String ufCrm,
        String especialidade,
        Boolean ativo ) {
}
