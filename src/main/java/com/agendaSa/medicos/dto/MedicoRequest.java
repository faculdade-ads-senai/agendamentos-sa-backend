package com.agendaSa.medicos.dto;

import com.agendaSa.usuarios.dto.DadosPessoaisRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.Locale;

public record MedicoRequest(
        @Positive Long usuarioId,
        @Size(min = 1, max = 120) String nome,
        @Email @Size(min = 1, max = 254) String email,
        @Valid DadosPessoaisRequest dadosPessoais,
        @NotBlank @Size(max = 20) String crm,
        @NotBlank @Pattern(regexp = "[A-Z]{2}") String ufCrm,
        @NotBlank @Size(max = 100) String especialidade) {
    public MedicoRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        crm = crm == null ? null : crm.strip();
        ufCrm = ufCrm == null ? null : ufCrm.strip().toUpperCase(Locale.ROOT);
        especialidade = especialidade == null ? null : especialidade.strip();
    }

    @AssertTrue(message = "Informe usuarioId ou nome, email e dadosPessoais, exclusivamente")
    public boolean isModoValido() {
        return usuarioId != null
                ? nome == null && email == null && dadosPessoais == null
                : nome != null
                        && !nome.isBlank()
                        && email != null
                        && !email.isBlank()
                        && dadosPessoais != null;
    }

    @Override
    public String toString() {
        return "MedicoRequest[protegido]";
    }

    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void desconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo nao permitido");
    }
}
