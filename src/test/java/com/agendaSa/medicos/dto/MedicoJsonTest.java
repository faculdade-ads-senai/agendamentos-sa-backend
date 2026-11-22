package com.agendaSa.medicos.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class MedicoJsonTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test void patchParcialAceitaFalseEPreservaAusentes() throws Exception {
        var request = mapper.readValue("{\"ativo\":false}", AtualizarMedicoRequest.class);
        assertEquals(Boolean.FALSE, request.ativo());
        assertNull(request.nome());
    }
    @Test void patchRejeitaNullExplicito() {
        assertThrows(Exception.class, () -> mapper.readValue("{\"ativo\":null}", AtualizarMedicoRequest.class));
    }
    @Test void patchRejeitaCampoExtra() {
        assertThrows(Exception.class, () -> mapper.readValue("{\"perfil\":\"ADMIN\"}", AtualizarMedicoRequest.class));
    }
    @Test void cadastroRejeitaCampoExtra() {
        assertThrows(Exception.class, () -> mapper.readValue("""
                {"nome":"Ana","email":"ana@email.com","crm":"123","ufCrm":"SP",
                 "especialidade":"Clínica","perfil":"ADMIN"}
                """, MedicoRequest.class));
    }
}
