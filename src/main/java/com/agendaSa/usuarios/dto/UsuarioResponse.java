package com.agendaSa.usuarios.dto;

import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;

import java.time.OffsetDateTime;

public record UsuarioResponse(long id, String nome, String email, Perfil perfil, boolean ativo,
                              OffsetDateTime criadoEm, OffsetDateTime atualizadoEm,
                              String statusCadastro, boolean master, OffsetDateTime ativadoEm, boolean cadastroCompleto) implements java.io.Serializable {
    public UsuarioResponse(long id, String nome, String email, Perfil perfil, boolean ativo,
            OffsetDateTime criadoEm, OffsetDateTime atualizadoEm, String statusCadastro, boolean master, OffsetDateTime ativadoEm) {
        this(id, nome, email, perfil, ativo, criadoEm, atualizadoEm, statusCadastro, master, ativadoEm, false);
    }
    public static UsuarioResponse from(Usuario usuario) {
        return new UsuarioResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(),
                usuario.getPerfil(), usuario.isAtivo(), usuario.getCriadoEm(), usuario.getAtualizadoEm(),
                usuario.getStatusCadastro(), usuario.isMaster(), usuario.getAtivadoEm(), usuario.isCadastroCompleto());
    }
}
