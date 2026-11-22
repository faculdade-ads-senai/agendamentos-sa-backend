package com.agendaSa.agendas.service;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.model.*;
import com.agendaSa.agendas.mapper.AgendaMapper;
import com.agendaSa.agendas.repository.*;
import com.agendaSa.medicos.model.Medico;
import com.agendaSa.medicos.repository.MedicoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AgendaServiceTest {
    private final AgendaMedicoRepository agendas = mock(AgendaMedicoRepository.class);
    private final BloqueioAgendaRepository bloqueios = mock(BloqueioAgendaRepository.class);
    private final OcupacaoAgendaRepository ocupacoes = mock(OcupacaoAgendaRepository.class);
    private final MedicoRepository medicos = mock(MedicoRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-23T12:10:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final AgendaService service = new AgendaService(agendas, bloqueios, ocupacoes, medicos, new AgendaMapper(), clock);
    private final Medico medico = new Medico();

    @BeforeEach void preparar() {
        medico.setAtivo(true);
        when(medicos.findById(1L)).thenReturn(Optional.of(medico));
        when(medicos.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(medico));
        when(agendas.findByMedico_IdOrderByDiaSemanaAscHoraInicioAsc(1L)).thenReturn(List.of());
    }

    private AgendaItemRequest item(String inicio, String fim, int duracao) {
        return new AgendaItemRequest((short) 1, LocalTime.parse(inicio), LocalTime.parse(fim), (short) duracao);
    }
    private AgendaMedico janela(String inicio, String fim, int duracao) {
        AgendaMedico j = new AgendaMedico();
        j.setDiaSemana((short) 1); j.setHoraInicio(LocalTime.parse(inicio));
        j.setHoraFim(LocalTime.parse(fim)); j.setDuracaoMinutos((short) duracao);
        return j;
    }
    private void erro422(AgendaItemRequest... itens) {
        var erro = assertThrows(ResponseStatusException.class,
                () -> service.substituir(1L, new AgendaMedicoRequest(List.of(itens))));
        assertEquals(422, erro.getStatusCode().value());
        verify(agendas, never()).saveAll(any());
    }

    @Test void recusaIntervaloInvertido() { erro422(item("10:00", "09:00", 30)); }
    @Test void recusaJanelaCurta() { erro422(item("10:00", "10:20", 30)); }
    @Test void recusaSobreposicaoMesmoComEntradaForaDeOrdem() {
        erro422(item("09:00", "11:00", 30), item("08:00", "10:00", 30));
    }
    @Test void aceitaAdjacentesEOrdena() {
        var r = service.substituir(1L, new AgendaMedicoRequest(List.of(item("10:00", "11:00", 60), item("08:00", "10:00", 30))));
        assertEquals(LocalTime.of(8, 0), r.janelas().getFirst().horaInicio());
        assertEquals(2, r.janelas().size());
    }
    @Test void reutilizaInativaEAlteraDuracao() {
        var antiga = janela("08:00", "10:00", 30); antiga.setAtivo(false);
        when(agendas.findByMedico_IdOrderByDiaSemanaAscHoraInicioAsc(1L)).thenReturn(List.of(antiga));
        service.substituir(1L, new AgendaMedicoRequest(List.of(item("08:00", "10:00", 60))));
        assertTrue(antiga.isAtivo()); assertEquals((short)60, antiga.getDuracaoMinutos());
        verify(agendas).saveAll(argThat(lista -> ((List<?>) lista).getFirst() == antiga));
    }
    @Test void agendaVaziaDesativaAntigas() {
        var antiga = janela("08:00", "10:00", 30);
        when(agendas.findByMedico_IdOrderByDiaSemanaAscHoraInicioAsc(1L)).thenReturn(List.of(antiga));
        assertTrue(service.substituir(1L, new AgendaMedicoRequest(List.of())).janelas().isEmpty());
        assertFalse(antiga.isAtivo());
    }
    @Test void medicoInativoNaoRecebeAgendaNemBloqueio() {
        medico.setAtivo(false);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.substituir(1L, new AgendaMedicoRequest(List.of()))).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.criarBloqueio(1L,
                new BloqueioAgendaRequest(OffsetDateTime.now(), OffsetDateTime.now().plusHours(1), "Reunião"))).getStatusCode().value());
    }
    @Test void inicioDoBloqueioComparaInstantesMesmoComFusosDiferentes() {
        var r = new BloqueioAgendaRequest(OffsetDateTime.parse("2026-11-23T10:00-03:00"),
                OffsetDateTime.parse("2026-11-23T12:00Z"), "Reunião");
        assertEquals(422, assertThrows(ResponseStatusException.class,
                () -> service.criarBloqueio(1L, r)).getStatusCode().value());
    }
    @Test void consultaMarcadaImpedeBloqueio() {
        when(ocupacoes.existeConsultaAgendadaNoPeriodo(anyLong(), any(), any())).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.criarBloqueio(1L,
                new BloqueioAgendaRequest(OffsetDateTime.now(), OffsetDateTime.now().plusHours(1), "Reunião"))).getStatusCode().value());
        verify(bloqueios, never()).save(any());
    }
    @Test void disponibilidadeExcluiPassadoBloqueioEOcupacaoComLimitesAdjacentes() {
        when(agendas.findByMedico_IdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(1L)).thenReturn(List.of(janela("08:00", "12:10", 30)));
        BloqueioAgenda bloqueio = new BloqueioAgenda();
        bloqueio.setInicio(OffsetDateTime.parse("2026-11-23T10:00-03:00"));
        bloqueio.setFim(OffsetDateTime.parse("2026-11-23T10:30-03:00"));
        when(bloqueios.findByMedico_IdAndAtivoTrueAndInicioLessThanAndFimGreaterThanOrderByInicioAsc(anyLong(), any(), any()))
                .thenReturn(List.of(bloqueio));
        when(ocupacoes.buscarConsultasAgendadasNoPeriodo(anyLong(), any(), any())).thenReturn(List.of(
                new OcupacaoAgendaRepository.PeriodoOcupado(OffsetDateTime.parse("2026-11-23T14:00Z"), OffsetDateTime.parse("2026-11-23T14:30Z"))));
        var livres = service.horariosDisponiveis(1L, LocalDate.of(2026,11,23));
        assertEquals(List.of(LocalTime.of(9,30), LocalTime.of(10,30), LocalTime.of(11,30)),
                livres.stream().map(h -> h.inicio().toLocalTime()).toList());
        assertTrue(livres.stream().allMatch(h -> h.inicio().getOffset().equals(ZoneOffset.ofHours(-3))));
        verify(ocupacoes, times(1)).buscarConsultasAgendadasNoPeriodo(anyLong(), any(), any());
    }
    @Test void passadoEInativoRetornamVazio() {
        assertTrue(service.horariosDisponiveis(1L, LocalDate.of(2026,11,22)).isEmpty());
        medico.setAtivo(false);
        assertTrue(service.horariosDisponiveis(1L, LocalDate.of(2026,11,24)).isEmpty());
        verifyNoInteractions(agendas, ocupacoes, bloqueios);
    }
    @Test void exclusaoRepetidaNaoApagaRegistro() {
        var b = new BloqueioAgenda(); b.setAtivo(false);
        when(bloqueios.findByIdAndMedico_Id(2L, 1L)).thenReturn(Optional.of(b));
        service.desativarBloqueio(1L, 2L);
        assertFalse(b.isAtivo());
        verify(bloqueios, never()).delete(any());
    }
    @Test void exclusaoDeBloqueioDeOutroMedicoRetorna404() {
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.desativarBloqueio(1L, 99L)).getStatusCode().value());
    }
}
