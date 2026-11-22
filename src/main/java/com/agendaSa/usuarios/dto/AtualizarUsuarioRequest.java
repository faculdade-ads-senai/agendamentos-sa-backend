package com.agendaSa.usuarios.dto;

import com.agendaSa.shared.enums.Perfil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record AtualizarUsuarioRequest(
        @NotBlank @Size(max = 120) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull Perfil perfil,
        @NotNull Boolean ativo,
        @Valid DadosPessoaisRequest dadosPessoais) {
    public AtualizarUsuarioRequest(String nome, String email, Perfil perfil, Boolean ativo) { this(nome, email, perfil, ativo, null); }
    @Override public String toString() { return "AtualizarUsuarioRequest[protegido]"; }
    public AtualizarUsuarioRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
