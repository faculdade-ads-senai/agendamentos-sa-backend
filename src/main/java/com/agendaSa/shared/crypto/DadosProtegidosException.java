package com.agendaSa.shared.crypto;

public class DadosProtegidosException extends RuntimeException {
    public DadosProtegidosException() { super("Nao foi possivel acessar os dados protegidos."); }
}
