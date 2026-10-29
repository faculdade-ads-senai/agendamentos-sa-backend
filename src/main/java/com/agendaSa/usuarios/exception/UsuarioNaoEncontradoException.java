package com.agendaSa.usuarios.exception;

public class UsuarioNaoEncontradoException extends RuntimeException {
    public UsuarioNaoEncontradoException(long id) {
        super("Usuário " + id + " não encontrado");
    }
}
