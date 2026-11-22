package com.agendaSa.usuarios.dto;

import com.agendaSa.shared.enums.Perfil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record CriarUsuarioRequest(
        @NotBlank @Size(max = 120) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull Perfil perfil,
        @NotNull @Valid DadosPessoaisRequest dadosPessoais) {
    public CriarUsuarioRequest(String nome, String email, Perfil perfil) { this(nome, email, perfil, null); }
    @Override public String toString() { return "CriarUsuarioRequest[protegido]"; }
    public CriarUsuarioRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
