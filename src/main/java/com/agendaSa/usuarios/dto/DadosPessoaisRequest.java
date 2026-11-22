package com.agendaSa.usuarios.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record DadosPessoaisRequest(@NotBlank @Size(max = 14) String cpf, @NotNull LocalDate dataNascimento,
                                   @Size(max = 40) String telefone, @Size(max = 500) String endereco) {
    @Override public String toString() { return "DadosPessoaisRequest[protegido]"; }
}
