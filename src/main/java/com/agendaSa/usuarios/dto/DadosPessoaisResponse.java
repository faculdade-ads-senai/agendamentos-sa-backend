package com.agendaSa.usuarios.dto;

import java.time.LocalDate;

public record DadosPessoaisResponse(long id, String nome, String email, String cpf, LocalDate dataNascimento,
                                    String telefone, String endereco, boolean cadastroCompleto) {
    @Override public String toString() { return "DadosPessoaisResponse[protegido]"; }
}
