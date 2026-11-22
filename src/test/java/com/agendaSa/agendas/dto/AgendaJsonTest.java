package com.agendaSa.agendas.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import jakarta.validation.Validation;
import java.time.LocalTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AgendaJsonTest {
    private final JsonMapper mapper = JsonMapper.builder().build();
    @Test void aceitaHoraComESemSegundosERespondeSempreComSegundos() {
        for (String hora : List.of("08:00", "08:00:00")) {
            var r = mapper.readValue("{\"diaSemana\":1,\"horaInicio\":\"" + hora + "\",\"horaFim\":\"10:00\",\"duracaoMinutos\":30}", AgendaItemRequest.class);
            assertEquals(LocalTime.of(8,0), r.horaInicio());
        }
        String json = mapper.writeValueAsString(new AgendaItemResponse((short)1, LocalTime.of(8,0), LocalTime.of(10,0), (short)30));
        assertTrue(json.contains("\"08:00:00\""));
    }
    @Test void recusaHoraInvalidaOuFracionada() {
        for (String hora : List.of("24:00", "25:00", "08:60", "08:00:60", "08:00:00.5", "8:00")) {
            assertThrows(Exception.class, () -> mapper.readValue("{\"diaSemana\":1,\"horaInicio\":\"" + hora + "\",\"horaFim\":\"10:00\",\"duracaoMinutos\":30}", AgendaItemRequest.class));
        }
    }
    @Test void recusaCamposExtrasEmTodosOsRequests() {
        assertThrows(Exception.class, () -> mapper.readValue("{\"janelas\":[],\"ativo\":true}", AgendaMedicoRequest.class));
        assertThrows(Exception.class, () -> mapper.readValue("{\"diaSemana\":1,\"medicoId\":9}", AgendaItemRequest.class));
        assertThrows(Exception.class, () -> mapper.readValue("{\"motivo\":\"Teste\",\"ativo\":false}", BloqueioAgendaRequest.class));
    }
    @Test void validaDuracaoDiaCamposObrigatoriosEElementosNulos() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var v = factory.getValidator();
            for (short minutos : new short[]{5,29,61,480}) {
                assertFalse(v.validate(new AgendaMedicoRequest(List.of(new AgendaItemRequest((short)1, LocalTime.of(8,0), LocalTime.of(10,0), minutos)))).isEmpty());
            }
            assertFalse(v.validate(new AgendaMedicoRequest(java.util.Arrays.asList((AgendaItemRequest)null))).isEmpty());
            assertFalse(v.validate(new AgendaItemRequest((short)0, null, null, null)).isEmpty());
            assertTrue(v.validate(new AgendaMedicoRequest(List.of())).isEmpty());
        }
    }
}
