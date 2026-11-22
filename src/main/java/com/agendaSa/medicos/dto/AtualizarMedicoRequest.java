package com.agendaSa.medicos.dto;

import jakarta.validation.constraints.*;
import java.util.Locale;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;
import java.util.Set;

public record AtualizarMedicoRequest(
        @Size(min = 1, max = 120) String nome,
        @Email @Size(min = 1, max = 254) String email,
        @Size(min = 1, max = 20) String crm,
        @Pattern(regexp = "[A-Z]{2}") String ufCrm,
        @Size(min = 1, max = 100) String especialidade,
        Boolean ativo) {
    @JsonAnySetter
    public void rejeitarCampoDesconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo desconhecido: " + campo);
    }
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static AtualizarMedicoRequest doJson(JsonNode json) {
        if (!json.isObject()) throw new IllegalArgumentException("Envie um objeto JSON");
        Set<String> permitidos = Set.of("nome", "email", "crm", "ufCrm", "especialidade", "ativo");
        for (String campo : json.propertyNames()) {
            if (!permitidos.contains(campo)) throw new IllegalArgumentException("Campo desconhecido: " + campo);
            JsonNode valor = json.get(campo);
            if (valor.isNull()) throw new IllegalArgumentException("Campo não pode ser null: " + campo);
            if (campo.equals("ativo") ? !valor.isBoolean() : !valor.isString()) {
                throw new IllegalArgumentException("Tipo inválido: " + campo);
            }
        }
        return new AtualizarMedicoRequest(
                texto(json, "nome"), texto(json, "email"), texto(json, "crm"),
                texto(json, "ufCrm"), texto(json, "especialidade"),
                json.has("ativo") ? json.get("ativo").booleanValue() : null);
    }

    private static String texto(JsonNode json, String campo) {
        return json.has(campo) ? json.get(campo).asString() : null;
    }

    public AtualizarMedicoRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        crm = crm == null ? null : crm.strip();
        ufCrm = ufCrm == null ? null : ufCrm.strip().toUpperCase(Locale.ROOT);
        especialidade = especialidade == null ? null : especialidade.strip();
    }
}
