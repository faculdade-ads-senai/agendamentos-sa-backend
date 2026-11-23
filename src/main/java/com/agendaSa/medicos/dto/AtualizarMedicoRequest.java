package com.agendaSa.medicos.dto;

import jakarta.validation.constraints.*;

import java.util.Locale;

public record AtualizarMedicoRequest(
        @Positive Long usuarioId,
        @Size(min = 1, max = 120) String nome,
        @Email @Size(min = 1, max = 254) String email,
        @Size(min = 1, max = 20) String crm,
        @Pattern(regexp = "[A-Z]{2}") String ufCrm,
        @Size(min = 1, max = 100) String especialidade,
        Boolean ativo) {
    @com.fasterxml.jackson.annotation.JsonCreator(
            mode = com.fasterxml.jackson.annotation.JsonCreator.Mode.DELEGATING)
    public static AtualizarMedicoRequest doJson(tools.jackson.databind.JsonNode json) {
        if (!json.isObject()) throw new IllegalArgumentException("Envie um objeto JSON");
        for (String campo : json.propertyNames()) {
            var value = json.get(campo);
            if (!java.util.Set.of(
                                    "usuarioId",
                                    "nome",
                                    "email",
                                    "crm",
                                    "ufCrm",
                                    "especialidade",
                                    "ativo")
                            .contains(campo)
                    || value.isNull())
                throw new IllegalArgumentException("Campo nao permitido ou nulo");
            boolean valido =
                    switch (campo) {
                        case "usuarioId" -> value.isIntegralNumber() && value.canConvertToLong();
                        case "ativo" -> value.isBoolean();
                        default -> value.isString();
                    };
            if (!valido) throw new IllegalArgumentException("Tipo invalido");
        }
        return new AtualizarMedicoRequest(
                json.has("usuarioId") ? json.get("usuarioId").asLong() : null,
                texto(json, "nome"),
                texto(json, "email"),
                texto(json, "crm"),
                texto(json, "ufCrm"),
                texto(json, "especialidade"),
                json.has("ativo") ? json.get("ativo").booleanValue() : null);
    }

    private static String texto(tools.jackson.databind.JsonNode json, String campo) {
        return json.has(campo) ? json.get(campo).asString() : null;
    }

    public AtualizarMedicoRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        crm = crm == null ? null : crm.strip();
        ufCrm = ufCrm == null ? null : ufCrm.strip().toUpperCase(Locale.ROOT);
        especialidade = especialidade == null ? null : especialidade.strip();
    }

    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void desconhecido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo nao permitido");
    }
}
