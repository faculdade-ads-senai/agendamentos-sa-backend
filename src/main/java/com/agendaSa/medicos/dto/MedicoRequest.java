package com.agendaSa.medicos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MedicoRequest(
        @NotNull @Positive Long usuarioId,
        @NotBlank @Size(max = 20) String crm,
        @NotBlank @Size(min = 2, max = 2) String ufCrm,
        @NotBlank @Size(max = 100) String especialidade) {
}
