package com.agendaSa.usuarios.dto;

import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.validation.SenhaValida;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record AtualizarUsuarioRequest(
        @NotBlank @Size(max = 120) String nome,
        @NotBlank @Email @Size(max = 254) String email,
        @SenhaValida String senha,
        @NotNull Perfil perfil,
        @NotNull Boolean ativo) {
    public AtualizarUsuarioRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
