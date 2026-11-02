package com.agendaSa.agendas.service;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.entity.*;
import com.agendaSa.agendas.exception.AgendaException;
import com.agendaSa.agendas.repository.*;
import com.agendaSa.medicos.entity.Medico;
import com.agendaSa.medicos.repository.MedicoRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class AgendaService {
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private final MedicoRepository medicos;
    private final AgendaMedicoRepository agendas;
    private final BloqueioAgendaRepository bloqueios;
    private final OcupacaoAgendaRepository ocupacoes;
    private final Clock clock;

    public AgendaService(
            MedicoRepository medicos,
            AgendaMedicoRepository agendas,
            BloqueioAgendaRepository bloqueios,
            OcupacaoAgendaRepository ocupacoes,
            Clock clock) {
        this.medicos = medicos;
        this.agendas = agendas;
        this.bloqueios = bloqueios;
        this.ocupacoes = ocupacoes;
        this.clock = clock;
    }

    private Medico medico(Long id, boolean escrita) {
        return (escrita ? medicos.buscarParaAtualizar(id) : medicos.findById(id))
                .orElseThrow(
                        () -> new AgendaException(HttpStatus.NOT_FOUND, "Médico não encontrado"));
    }

    private void exigirAtivo(Medico m) {
        if (!m.isAtivo()) throw new AgendaException(HttpStatus.CONFLICT, "Médico inativo");
    }

    public AgendaMedicoResponse consultar(Long id) {
        medico(id, false);
        return resposta(id);
    }

    private AgendaMedicoResponse resposta(Long id) {
        return new AgendaMedicoResponse(
                id,
                agendas.findByMedicoIdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(id).stream()
                        .map(
                                a ->
                                        new AgendaItemRequest(
                                                a.getDiaSemana(),
                                                a.getHoraInicio(),
                                                a.getHoraFim(),
                                                a.getDuracaoMinutos()))
                        .toList());
    }

    @Transactional
    public AgendaMedicoResponse substituir(Long id, AgendaMedicoRequest request) {
        Medico m = medico(id, true);
        exigirAtivo(m);
        var itens = new ArrayList<>(request.janelas());
        itens.sort(
                Comparator.comparing(AgendaItemRequest::diaSemana)
                        .thenComparing(AgendaItemRequest::horaInicio));
        for (int i = 0; i < itens.size(); i++) {
            var a = itens.get(i);
            if (!a.horaInicio().isBefore(a.horaFim())
                    || a.horaInicio().plusMinutes(a.duracaoMinutos()).isAfter(a.horaFim())
                    || Duration.between(a.horaInicio(), a.horaFim()).toMinutes()
                            < a.duracaoMinutos())
                throw new AgendaException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "A janela deve ter início anterior ao fim e comportar uma consulta"
                            + " completa");
            if (i > 0) {
                var anterior = itens.get(i - 1);
                if (anterior.diaSemana().equals(a.diaSemana())
                        && a.horaInicio().isBefore(anterior.horaFim()))
                    throw new AgendaException(
                            HttpStatus.UNPROCESSABLE_ENTITY,
                            "Janelas do mesmo dia não podem se sobrepor");
            }
        }
        // Reuse identical windows, including inactive ones, because V1 has a non-partial unique
        // key.
        var existentes = agendas.findByMedicoIdOrderByDiaSemanaAscHoraInicioAsc(id);
        existentes.forEach(a -> a.setAtivo(false));
        for (var item : itens) {
            var a =
                    existentes.stream()
                            .filter(
                                    e ->
                                            e.getDiaSemana().equals(item.diaSemana())
                                                    && e.getHoraInicio().equals(item.horaInicio())
                                                    && e.getHoraFim().equals(item.horaFim()))
                            .findFirst()
                            .orElseGet(AgendaMedico::new);
            a.setMedico(m);
            a.setDiaSemana(item.diaSemana());
            a.setHoraInicio(item.horaInicio());
            a.setHoraFim(item.horaFim());
            a.setDuracaoMinutos(item.duracaoMinutos());
            a.setAtivo(true);
            agendas.save(a);
        }
        agendas.flush();
        return resposta(id);
    }

    public List<BloqueioAgendaResponse> listarBloqueios(Long id) {
        medico(id, false);
        return bloqueios.findByMedicoIdAndAtivoTrueOrderByInicioAsc(id).stream()
                .map(this::respostaBloqueio)
                .toList();
    }

    private BloqueioAgendaResponse respostaBloqueio(BloqueioAgenda b) {
        return new BloqueioAgendaResponse(
                b.getId(),
                b.getMedico().getId(),
                b.getInicio(),
                b.getFim(),
                b.getMotivo(),
                b.isAtivo());
    }

    @Transactional
    public BloqueioAgendaResponse criarBloqueio(Long id, BloqueioAgendaRequest r) {
        var m = medico(id, true);
        exigirAtivo(m);
        if (!r.inicio().isBefore(r.fim()))
            throw new AgendaException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "O início deve ser anterior ao fim");
        if (!ocupacoes.buscar(id, r.inicio(), r.fim()).isEmpty())
            throw new AgendaException(
                    HttpStatus.CONFLICT,
                    "Há consultas agendadas nesse período; resolva-as antes de bloquear");
        var b = new BloqueioAgenda();
        b.setMedico(m);
        b.setInicio(r.inicio());
        b.setFim(r.fim());
        b.setMotivo(r.motivo().strip());
        return respostaBloqueio(bloqueios.saveAndFlush(b));
    }

    @Transactional
    public void desativarBloqueio(Long id, Long bloqueioId) {
        medico(id, true);
        var b =
                bloqueios
                        .findByIdAndMedicoId(bloqueioId, id)
                        .orElseThrow(
                                () ->
                                        new AgendaException(
                                                HttpStatus.NOT_FOUND,
                                                "Bloqueio não encontrado para esse médico"));
        b.setAtivo(false);
    }

    public List<HorarioDisponivelResponse> horarios(Long id, LocalDate data) {
        var m = medico(id, false);
        var agora = clock.instant();
        if (!m.isAtivo() || data.isBefore(LocalDate.now(clock.withZone(FUSO)))) return List.of();
        var inicioDia = data.atStartOfDay(FUSO).toOffsetDateTime();
        var fimDia = data.plusDays(1).atStartOfDay(FUSO).toOffsetDateTime();
        var indisponiveis = bloqueios.buscarSobrepostos(id, inicioDia, fimDia);
        var reservas = ocupacoes.buscar(id, inicioDia, fimDia);
        List<HorarioDisponivelResponse> livres = new ArrayList<>();
        for (var a : agendas.findByMedicoIdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(id)) {
            if (a.getDiaSemana() != data.getDayOfWeek().getValue()) continue;
            var inicio = data.atTime(a.getHoraInicio()).atZone(FUSO).toOffsetDateTime();
            var limite = data.atTime(a.getHoraFim()).atZone(FUSO).toOffsetDateTime();
            if (a.getDuracaoMinutos() == null || a.getDuracaoMinutos() < 5)
                throw new AgendaException(
                        HttpStatus.CONFLICT, "Duração inválida na agenda cadastrada");
            while (!inicio.plusMinutes(a.getDuracaoMinutos()).isAfter(limite)) {
                var fim = inicio.plusMinutes(a.getDuracaoMinutos());
                final var ini = inicio;
                if (inicio.toInstant().isAfter(agora)
                        && indisponiveis.stream()
                                .noneMatch(b -> sobrepoe(ini, fim, b.getInicio(), b.getFim()))
                        && reservas.stream()
                                .noneMatch(o -> sobrepoe(ini, fim, o.inicio(), o.fim())))
                    livres.add(new HorarioDisponivelResponse(inicio, fim));
                inicio = fim;
            }
        }
        return livres.stream()
                .distinct()
                .sorted(Comparator.comparing(HorarioDisponivelResponse::inicio))
                .toList();
    }

    private boolean sobrepoe(
            OffsetDateTime a, OffsetDateTime b, OffsetDateTime c, OffsetDateTime d) {
        return a.isBefore(d) && b.isAfter(c);
    }
}
