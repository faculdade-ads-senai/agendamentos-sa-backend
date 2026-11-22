package com.agendaSa.medicos.dto;

import jakarta.validation.constraints.*;
import java.util.Locale;
import com.fasterxml.jackson.annotation.JsonAnySetter;

public record MedicoRequest(
        @NotBlank @Size(max = 120) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 20) String crm,
        @NotBlank @Pattern(regexp = "[A-Z]{2}") String ufCrm,
        @NotBlank @Size(max = 100) String especialidade) {
    @JsonAnySetter
    public void rejeitarCampoDesconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo desconhecido: " + campo);
    }
    public MedicoRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        crm = crm == null ? null : crm.strip();
        ufCrm = ufCrm == null ? null : ufCrm.strip().toUpperCase(Locale.ROOT);
        especialidade = especialidade == null ? null : especialidade.strip();
    }
}
