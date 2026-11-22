package com.agendaSa.usuarios.validation;

import com.agendaSa.usuarios.dto.DadosPessoaisRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;

public final class DadosPessoaisValidator {
    private DadosPessoaisValidator() {}
    public static DadosPessoaisRequest validar(DadosPessoaisRequest value) {
        if (value == null) throw invalido("Informe os dados pessoais obrigatorios.");
        String cpf = normalizarCpf(value.cpf());
        if (value.dataNascimento() == null || value.dataNascimento().getYear() < 1
                || value.dataNascimento().isAfter(LocalDate.now(ZoneId.of("America/Sao_Paulo"))))
            throw invalido("Informe uma data de nascimento valida e nao futura.");
        return new DadosPessoaisRequest(cpf, value.dataNascimento(), telefone(value.telefone()), endereco(value.endereco()));
    }
    public static String normalizarCpf(String input) {
        if (input == null || !input.strip().matches("(?:[0-9]{11}|[0-9]{3}\\.[0-9]{3}\\.[0-9]{3}-[0-9]{2})"))
            throw invalido("Informe um CPF valido.");
        String cpf = input.strip().replace(".", "").replace("-", "");
        if (cpf.chars().distinct().count() == 1) throw invalido("Informe um CPF valido.");
        for (int length = 9; length <= 10; length++) {
            int sum = 0;
            for (int i = 0; i < length; i++) sum += (cpf.charAt(i) - '0') * (length + 1 - i);
            int digit = 11 - sum % 11;
            if (digit >= 10) digit = 0;
            if (digit != cpf.charAt(length) - '0') throw invalido("Informe um CPF valido.");
        }
        return cpf;
    }
    public static String telefone(String input) {
        if (input == null || input.isBlank()) return null;
        if (input.length() > 40 || !input.matches("[+0-9 ()-]+")) throw invalido("Informe telefone internacional com codigo do pais.");
        String phone = input.replaceAll("[ ()-]", "");
        if (!phone.matches("\\+[1-9][0-9]{6,14}")) throw invalido("Informe telefone internacional com codigo do pais.");
        return phone;
    }
    public static String endereco(String input) {
        if (input == null || input.isBlank()) return null;
        String address = input.strip();
        if (address.length() > 500) throw invalido("Informe endereco de ate 500 caracteres.");
        return address;
    }
    private static ResponseStatusException invalido(String detail) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail); }
}
