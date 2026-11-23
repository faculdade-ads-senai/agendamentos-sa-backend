package com.agendaSa.medicos.dto;

import java.time.OffsetDateTime;

public record MedicoResponse(
        Long id,
        Long usuarioId,
        String nome,
        String email,
        String crm,
        String ufCrm,
        String especialidade,
        boolean ativo,
        OffsetDateTime criadoEm,
        OffsetDateTime atualizadoEm) {}
