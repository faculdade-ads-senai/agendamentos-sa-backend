package com.agendaSa.agendas;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.entity.*;
import com.agendaSa.agendas.exception.AgendaException;
import com.agendaSa.agendas.repository.*;
import com.agendaSa.agendas.service.AgendaService;
import com.agendaSa.medicos.entity.Medico;
import com.agendaSa.medicos.repository.MedicoRepository;

import org.junit.jupiter.api.*;

import java.time.*;
import java.util.*;

class AgendaServiceTest {
    MedicoRepository medicos;
    AgendaMedicoRepository agendas;
    BloqueioAgendaRepository bloqueios;
    OcupacaoAgendaRepository ocupacoes;
    AgendaService service;
    Medico medico;
    final LocalDate dia = LocalDate.of(2026, 11, 3);

    OffsetDateTime hora(String h) {
        return OffsetDateTime.parse("2026-11-03T" + h + ":00-03:00");
    }

    AgendaItemRequest item(String inicio, String fim) {
        return new AgendaItemRequest(
                (short) 2, LocalTime.parse(inicio), LocalTime.parse(fim), (short) 30);
    }

    @BeforeEach
    void preparar() {
        medicos = mock(MedicoRepository.class);
        agendas = mock(AgendaMedicoRepository.class);
        bloqueios = mock(BloqueioAgendaRepository.class);
        ocupacoes = mock(OcupacaoAgendaRepository.class);
        medico = new Medico();
        when(medicos.findById(1L)).thenReturn(Optional.of(medico));
        when(medicos.buscarParaAtualizar(1L)).thenReturn(Optional.of(medico));
        service =
                new AgendaService(
                        medicos,
                        agendas,
                        bloqueios,
                        ocupacoes,
                        Clock.fixed(Instant.parse("2026-11-03T10:00:00Z"), ZoneOffset.UTC));
    }

    AgendaMedico janela() {
        var a = new AgendaMedico();
        a.setMedico(medico);
        a.setDiaSemana((short) 2);
        a.setHoraInicio(LocalTime.of(8, 0));
        a.setHoraFim(LocalTime.of(10, 0));
        a.setDuracaoMinutos((short) 30);
        return a;
    }

    void agenda() {
        when(agendas.findByMedicoIdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(1L))
                .thenReturn(List.of(janela()));
    }

    @Test
    void geraHorariosComFuso() {
        agenda();
        var livres = service.horarios(1L, dia);
        assertEquals(4, livres.size());
        assertEquals(hora("08:00"), livres.getFirst().inicio());
    }

    @Test
    void retiraBloqueiosEReservasComIntervaloSemiaberto() {
        agenda();
        var b = new BloqueioAgenda();
        b.setInicio(hora("08:15"));
        b.setFim(hora("08:45"));
        when(bloqueios.buscarSobrepostos(eq(1L), any(), any())).thenReturn(List.of(b));
        when(ocupacoes.buscar(eq(1L), any(), any()))
                .thenReturn(
                        List.of(
                                new OcupacaoAgendaRepository.Ocupacao(
                                        hora("09:00"), hora("09:30"))));
        var livres = service.horarios(1L, dia);
        assertEquals(1, livres.size());
        assertEquals(hora("09:30"), livres.getFirst().inicio());
    }

    @Test
    void excluiHorarioJaIniciado() {
        agenda();
        service =
                new AgendaService(
                        medicos,
                        agendas,
                        bloqueios,
                        ocupacoes,
                        Clock.fixed(hora("08:15").toInstant(), ZoneOffset.UTC));
        assertEquals(hora("08:30"), service.horarios(1L, dia).getFirst().inicio());
    }

    @Test
    void retornaVazioParaDiaPassado() {
        assertTrue(service.horarios(1L, dia.minusDays(1)).isEmpty());
    }

    @Test
    void retornaVazioParaMedicoInativo() {
        medico.setAtivo(false);
        assertTrue(service.horarios(1L, dia).isEmpty());
    }

    @Test
    void naoGeraConsultaIncompleta() {
        var a = janela();
        a.setHoraFim(LocalTime.of(9, 10));
        when(agendas.findByMedicoIdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(1L))
                .thenReturn(List.of(a));
        assertEquals(2, service.horarios(1L, dia).size());
    }

    @Test
    void naoGeraEmOutroDiaDaSemana() {
        agenda();
        assertTrue(service.horarios(1L, dia.plusDays(1)).isEmpty());
    }

    @Test
    void rejeitaMedicoInexistente() {
        assertEquals(
                404,
                assertThrows(AgendaException.class, () -> service.consultar(999L))
                        .getStatus()
                        .value());
    }

    @Test
    void rejeitaJanelasSobrepostas() {
        assertEquals(
                422,
                assertThrows(
                                AgendaException.class,
                                () ->
                                        service.substituir(
                                                1L,
                                                new AgendaMedicoRequest(
                                                        List.of(
                                                                item("08:00", "10:00"),
                                                                item("09:00", "11:00")))))
                        .getStatus()
                        .value());
        verify(agendas, never()).save(any());
    }

    @Test
    void rejeitaIntervaloInvertido() {
        assertThrows(
                AgendaException.class,
                () ->
                        service.substituir(
                                1L, new AgendaMedicoRequest(List.of(item("10:00", "08:00")))));
    }

    @Test
    void rejeitaJanelaMenorQueConsulta() {
        assertThrows(
                AgendaException.class,
                () ->
                        service.substituir(
                                1L, new AgendaMedicoRequest(List.of(item("08:00", "08:10")))));
    }

    @Test
    void permiteJanelasAdjacentes() {
        assertDoesNotThrow(
                () ->
                        service.substituir(
                                1L,
                                new AgendaMedicoRequest(
                                        List.of(item("08:00", "09:00"), item("09:00", "10:00")))));
        verify(agendas, times(2)).save(any());
    }

    @Test
    void reutilizaJanelaInativaSemViolarChaveUnica() {
        var a = janela();
        a.setAtivo(false);
        when(agendas.findByMedicoIdOrderByDiaSemanaAscHoraInicioAsc(1L)).thenReturn(List.of(a));
        service.substituir(1L, new AgendaMedicoRequest(List.of(item("08:00", "10:00"))));
        verify(agendas).save(same(a));
        assertTrue(a.isAtivo());
    }

    @Test
    void listaVaziaDesativaAgendaAnterior() {
        var a = janela();
        when(agendas.findByMedicoIdOrderByDiaSemanaAscHoraInicioAsc(1L)).thenReturn(List.of(a));
        service.substituir(1L, new AgendaMedicoRequest(List.of()));
        assertFalse(a.isAtivo());
    }

    @Test
    void rejeitaBloqueioSobreConsulta() {
        when(ocupacoes.buscar(eq(1L), any(), any()))
                .thenReturn(
                        List.of(
                                new OcupacaoAgendaRepository.Ocupacao(
                                        hora("08:00"), hora("08:30"))));
        assertEquals(
                409,
                assertThrows(
                                AgendaException.class,
                                () ->
                                        service.criarBloqueio(
                                                1L,
                                                new BloqueioAgendaRequest(
                                                        hora("08:00"), hora("09:00"), "Reunião")))
                        .getStatus()
                        .value());
    }

    @Test
    void rejeitaBloqueioInvertido() {
        assertThrows(
                AgendaException.class,
                () ->
                        service.criarBloqueio(
                                1L,
                                new BloqueioAgendaRequest(
                                        hora("09:00"), hora("08:00"), "Ausência")));
    }

    @Test
    void naoDesativaBloqueioDeOutroMedico() {
        assertEquals(
                404,
                assertThrows(AgendaException.class, () -> service.desativarBloqueio(1L, 5L))
                        .getStatus()
                        .value());
    }

    @Test
    void desativaSemExcluir() {
        var b = new BloqueioAgenda();
        when(bloqueios.findByIdAndMedicoId(5L, 1L)).thenReturn(Optional.of(b));
        service.desativarBloqueio(1L, 5L);
        assertFalse(b.isAtivo());
        verify(bloqueios, never()).delete(any());
    }
}
