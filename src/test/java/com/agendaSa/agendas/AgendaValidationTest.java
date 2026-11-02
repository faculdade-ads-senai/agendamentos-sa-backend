package com.agendaSa.agendas;

import static org.junit.jupiter.api.Assertions.*;

import com.agendaSa.agendas.dto.*;

import jakarta.validation.*;

import org.junit.jupiter.api.*;

import java.time.*;
import java.util.*;

class AgendaValidationTest {
    @Test
    void validaItensDaLista() {
        try (var f = Validation.buildDefaultValidatorFactory()) {
            assertFalse(
                    f.getValidator()
                            .validate(
                                    new AgendaMedicoRequest(
                                            List.of(
                                                    new AgendaItemRequest(
                                                            (short) 8, null, null, (short) 0))))
                            .isEmpty());
        }
    }

    @Test
    void rejeitaItemNulo() {
        try (var f = Validation.buildDefaultValidatorFactory()) {
            assertFalse(
                    f.getValidator()
                            .validate(
                                    new AgendaMedicoRequest(
                                            Arrays.asList((AgendaItemRequest) null)))
                            .isEmpty());
        }
    }

    @Test
    void aceitaListaVazia() {
        try (var f = Validation.buildDefaultValidatorFactory()) {
            assertTrue(f.getValidator().validate(new AgendaMedicoRequest(List.of())).isEmpty());
        }
    }

    @Test
    void rejeitaMotivoVazio() {
        try (var f = Validation.buildDefaultValidatorFactory()) {
            assertFalse(
                    f.getValidator()
                            .validate(
                                    new BloqueioAgendaRequest(
                                            OffsetDateTime.now(), OffsetDateTime.now(), "   "))
                            .isEmpty());
        }
    }
}
