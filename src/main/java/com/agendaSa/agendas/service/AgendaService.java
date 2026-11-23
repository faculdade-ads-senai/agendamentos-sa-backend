package com.agendaSa.agendas.service;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.mapper.AgendaMapper;
import com.agendaSa.agendas.model.*;
import com.agendaSa.agendas.repository.*;
import com.agendaSa.medicos.exception.MedicoNaoEncontradoException;
import com.agendaSa.medicos.model.Medico;
import com.agendaSa.medicos.repository.MedicoRepository;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;

@Service
@Validated
public class AgendaService {
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private final AgendaMedicoRepository agendas;
    private final BloqueioAgendaRepository bloqueios;
    private final OcupacaoAgendaRepository ocupacoes;
    private final MedicoRepository medicos;
    private final AgendaMapper mapper;
    private final Clock clock;

    public AgendaService(
            AgendaMedicoRepository agendas,
            BloqueioAgendaRepository bloqueios,
            OcupacaoAgendaRepository ocupacoes,
            MedicoRepository medicos,
            AgendaMapper mapper,
            Clock clock) {
        this.agendas = agendas;
        this.bloqueios = bloqueios;
        this.ocupacoes = ocupacoes;
        this.medicos = medicos;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AgendaMedicoResponse consultar(Long medicoId) {
        buscarMedico(medicoId, false);
        return mapper.agenda(
                medicoId,
                agendas.findByMedico_IdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(medicoId));
    }

    @Transactional
    public AgendaMedicoResponse substituir(Long medicoId, @Valid AgendaMedicoRequest request) {
        Medico medico = buscarMedico(medicoId, true);
        exigirAtivo(medico);
        List<AgendaItemRequest> novas = new ArrayList<>(request.janelas());
        novas.sort(
                Comparator.comparing(AgendaItemRequest::diaSemana)
                        .thenComparing(AgendaItemRequest::horaInicio));
        validarJanelas(novas);
        // A chave única inclui as inativas: reutilizar evita duplicar uma janela antiga.
        List<AgendaMedico> existentes =
                agendas.findByMedico_IdOrderByDiaSemanaAscHoraInicioAsc(medicoId);
        existentes.forEach(janela -> janela.setAtivo(false));
        List<AgendaMedico> ativas = new ArrayList<>();
        for (AgendaItemRequest item : novas) {
            AgendaMedico janela =
                    existentes.stream()
                            .filter(atual -> mesmaJanela(atual, item))
                            .findFirst()
                            .orElseGet(AgendaMedico::new);
            janela.setMedico(medico);
            janela.setDiaSemana(item.diaSemana());
            janela.setHoraInicio(item.horaInicio());
            janela.setHoraFim(item.horaFim());
            janela.setDuracaoMinutos(item.duracaoMinutos());
            janela.setAtivo(true);
            ativas.add(janela);
        }
        agendas.saveAll(ativas);
        // Nenhuma consulta já marcada é alterada pela troca da agenda semanal.
        return mapper.agenda(medicoId, ativas);
    }

    @Transactional(readOnly = true)
    public List<BloqueioAgendaResponse> listarBloqueios(Long medicoId) {
        buscarMedico(medicoId, false);
        return bloqueios.findByMedico_IdAndAtivoTrueOrderByInicioAsc(medicoId).stream()
                .map(mapper::bloqueio)
                .toList();
    }

    @Transactional
    public BloqueioAgendaResponse criarBloqueio(
            Long medicoId, @Valid BloqueioAgendaRequest request) {
        Medico medico = buscarMedico(medicoId, true);
        exigirAtivo(medico);
        if (!request.inicio().isBefore(request.fim())) {
            throw regra("O início do bloqueio deve ser anterior ao fim");
        }
        if (ocupacoes.existeConsultaAgendadaNoPeriodo(medicoId, request.inicio(), request.fim())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Existe consulta agendada no período do bloqueio");
        }
        BloqueioAgenda bloqueio = new BloqueioAgenda();
        bloqueio.setMedico(medico);
        bloqueio.setInicio(request.inicio());
        bloqueio.setFim(request.fim());
        bloqueio.setMotivo(request.motivo());
        return mapper.bloqueio(bloqueios.save(bloqueio));
    }

    @Transactional
    public void desativarBloqueio(Long medicoId, Long bloqueioId) {
        buscarMedico(medicoId, true);
        BloqueioAgenda bloqueio =
                bloqueios
                        .findByIdAndMedico_Id(bloqueioId, medicoId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "Bloqueio não encontrado"));
        // Repetir a exclusão funciona; também é possível limpar bloqueios de médico inativo.
        bloqueio.setAtivo(false);
    }

    @Transactional(readOnly = true)
    public List<HorarioDisponivelResponse> horariosDisponiveis(Long medicoId, LocalDate data) {
        return horariosDisponiveis(medicoId, data, null);
    }

    @Transactional(readOnly = true)
    public List<HorarioDisponivelResponse> horariosDisponiveis(
            Long medicoId, LocalDate data, Long excluirId) {
        Medico medico = buscarMedico(medicoId, false);
        OffsetDateTime agora = OffsetDateTime.now(clock);
        if (!habilitado(medico) || data.isBefore(agora.atZoneSameInstant(FUSO).toLocalDate()))
            return List.of();
        List<AgendaMedico> janelas =
                agendas
                        .findByMedico_IdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(medicoId)
                        .stream()
                        .filter(janela -> janela.getDiaSemana() == data.getDayOfWeek().getValue())
                        .toList();
        if (janelas.isEmpty()) return List.of();
        OffsetDateTime inicioDia = data.atStartOfDay(FUSO).toOffsetDateTime();
        OffsetDateTime fimDia = data.plusDays(1).atStartOfDay(FUSO).toOffsetDateTime();
        // Carrega os impedimentos do dia em lote, sem consultar o banco por horário.
        List<BloqueioAgenda> impedimentos =
                bloqueios
                        .findByMedico_IdAndAtivoTrueAndInicioLessThanAndFimGreaterThanOrderByInicioAsc(
                                medicoId, fimDia, inicioDia);
        List<OcupacaoAgendaRepository.PeriodoOcupado> consultas =
                ocupacoes.buscarConsultasAgendadasNoPeriodo(medicoId, inicioDia, fimDia, excluirId);
        List<HorarioDisponivelResponse> livres = new ArrayList<>();
        for (AgendaMedico janela : janelas) {
            OffsetDateTime inicio =
                    data.atTime(janela.getHoraInicio()).atZone(FUSO).toOffsetDateTime();
            OffsetDateTime limite =
                    data.atTime(janela.getHoraFim()).atZone(FUSO).toOffsetDateTime();
            while (!inicio.plusMinutes(janela.getDuracaoMinutos()).isAfter(limite)) {
                OffsetDateTime fim = inicio.plusMinutes(janela.getDuracaoMinutos());
                OffsetDateTime candidato = inicio;
                boolean bloqueado =
                        impedimentos.stream()
                                .anyMatch(b -> sobrepoe(candidato, fim, b.getInicio(), b.getFim()));
                boolean ocupado =
                        consultas.stream()
                                .anyMatch(c -> sobrepoe(candidato, fim, c.inicio(), c.fim()));
                if (inicio.isAfter(agora) && !bloqueado && !ocupado) {
                    livres.add(new HorarioDisponivelResponse(inicio, fim));
                }
                inicio = fim;
            }
        }
        livres.sort(Comparator.comparing(HorarioDisponivelResponse::inicio));
        return List.copyOf(livres);
    }

    private Medico buscarMedico(Long id, boolean bloquear) {
        // Agendamento e agenda devem usar o mesmo lock ao escrever dados do médico.
        return (bloquear ? medicos.buscarPorIdComBloqueio(id) : medicos.findById(id))
                .orElseThrow(() -> new MedicoNaoEncontradoException(id));
    }

    @Transactional(readOnly = true)
    public HorarioDisponivelResponse reservarHorario(
            Long medicoId, OffsetDateTime inicio, Long excluirId) {
        var medico = buscarMedico(medicoId, false);
        var local = inicio.atZoneSameInstant(FUSO);
        boolean janelaValida =
                agendas
                        .findByMedico_IdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(medicoId)
                        .stream()
                        .filter(j -> j.getDiaSemana() == local.getDayOfWeek().getValue())
                        .anyMatch(
                                j -> {
                                    var minutos =
                                            Duration.between(
                                                    j.getHoraInicio(), local.toLocalTime());
                                    return !minutos.isNegative()
                                            && minutos.getSeconds() % (j.getDuracaoMinutos() * 60L)
                                                    == 0
                                            && local.getNano() == 0
                                            && !local.toLocalTime()
                                                    .plusMinutes(j.getDuracaoMinutos())
                                                    .isAfter(j.getHoraFim())
                                            && !local.toLocalTime().isBefore(j.getHoraInicio())
                                            && local.toLocalTime().isBefore(j.getHoraFim());
                                });
        if (!habilitado(medico) || !inicio.isAfter(OffsetDateTime.now(clock)) || !janelaValida)
            throw regra("Horario fora da agenda, no passado ou medico inativo");
        return horariosDisponiveis(medicoId, local.toLocalDate(), excluirId).stream()
                .filter(h -> h.inicio().isEqual(inicio))
                .findFirst()
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.CONFLICT, "Horario indisponivel"));
    }

    private boolean habilitado(Medico medico) {
        var u = medico.getUsuario();
        return medico.isAtivo()
                && (u == null
                        || (u.isAtivo()
                                && u.getPerfil() == com.agendaSa.shared.enums.Perfil.MEDICO));
    }

    private void exigirAtivo(Medico medico) {
        if (!habilitado(medico))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Médico está inativo");
    }

    private void validarJanelas(List<AgendaItemRequest> janelas) {
        AgendaItemRequest anterior = null;
        for (AgendaItemRequest janela : janelas) {
            if (!janela.horaInicio().isBefore(janela.horaFim())) {
                throw regra("O início da janela deve ser anterior ao fim");
            }
            if (Duration.between(janela.horaInicio(), janela.horaFim())
                            .compareTo(Duration.ofMinutes(janela.duracaoMinutos()))
                    < 0) {
                throw regra("A janela deve comportar ao menos uma consulta");
            }
            if (anterior != null
                    && anterior.diaSemana().equals(janela.diaSemana())
                    && janela.horaInicio().isBefore(anterior.horaFim())) {
                throw regra("Janelas do mesmo dia não podem se sobrepor");
            }
            anterior = janela;
        }
    }

    private boolean mesmaJanela(AgendaMedico atual, AgendaItemRequest nova) {
        return atual.getDiaSemana().equals(nova.diaSemana())
                && atual.getHoraInicio().equals(nova.horaInicio())
                && atual.getHoraFim().equals(nova.horaFim());
    }

    private boolean sobrepoe(
            OffsetDateTime inicio,
            OffsetDateTime fim,
            OffsetDateTime outroInicio,
            OffsetDateTime outroFim) {
        // Intervalos adjacentes são permitidos: [início, fim).
        return inicio.isBefore(outroFim) && fim.isAfter(outroInicio);
    }

    private ResponseStatusException regra(String mensagem) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, mensagem);
    }
}
