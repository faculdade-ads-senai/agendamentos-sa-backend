package com.agendaSa.usuarios.exception;

public class EmailDuplicadoException extends RuntimeException {
    public EmailDuplicadoException() {
        super("Já existe um usuário com este email");
    }
}
