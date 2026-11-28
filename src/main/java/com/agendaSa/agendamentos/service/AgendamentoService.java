package com.agendaSa.agendamentos.service;

import com.agendaSa.agendamentos.dto.*;
import com.agendaSa.agendamentos.model.*;
import com.agendaSa.agendamentos.repository.AgendamentoRepository;
import com.agendaSa.agendas.service.AgendaService;
import com.agendaSa.medicos.repository.MedicoRepository;
import com.agendaSa.outbox.OutboxService;
import com.agendaSa.shared.dto.Pagina;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.shared.security.UsuarioAtual;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;

@Service
@Transactional(readOnly = true)
public class AgendamentoService {
    private final AgendamentoRepository consultas;
    private final MedicoRepository medicos;
    private final UsuarioRepository usuarios;
    private final AgendaService agendas;
    private final UsuarioAtual atual;
    private final Clock clock;
    private final OutboxService outbox;
    private final HistoricoAgendamentoService historicos;

    public AgendamentoService(
            AgendamentoRepository c,
            MedicoRepository m,
            UsuarioRepository u,
            AgendaService a,
            UsuarioAtual auth,
            Clock clock,
            OutboxService o,
            HistoricoAgendamentoService historicos) {
        consultas = c;
        medicos = m;
        usuarios = u;
        agendas = a;
        atual = auth;
        this.clock = clock;
        outbox = o;
        this.historicos = historicos;
    }

    @Transactional
    public AgendamentoResponse criar(CriarAgendamentoRequest r) {
        var ator = atual.exigir(Perfil.ADMIN, Perfil.PACIENTE);
        long pacienteId =
                ator.getPerfil() == Perfil.PACIENTE
                        ? ator.getId()
                        : r.pacienteId() == null ? 0 : r.pacienteId();
        var medico =
                medicos.buscarPorIdComBloqueio(r.medicoId())
                        .orElseThrow(() -> erro(404, "Medico nao encontrado"));
        var paciente =
                usuarios.lockById(pacienteId)
                        .orElseThrow(() -> erro(404, "Paciente nao encontrado"));
        habilitarPaciente(paciente);
        var slot = agendas.reservarHorario(medico.getId(), r.inicio(), null);
        var a = new Agendamento();
        a.setPaciente(paciente);
        a.setMedico(medico);
        a.setCriadoPor(ator);
        a.setInicio(slot.inicio());
        a.setFim(slot.fim());
        consultas.saveAndFlush(a);
        outbox.registrar(a, "CONSULTA_AGENDADA", ator.getId());
        return resposta(a);
    }

    public AgendamentoResponse buscar(long id) {
        var a = encontrar(id);
        autorizar(a, atual.obter());
        return resposta(a);
    }

    public Pagina<AgendamentoResponse> listar(
            boolean me,
            Pageable page,
            StatusAgendamento status,
            LocalDate inicio,
            LocalDate fim,
            Long medicoId,
            Long pacienteId) {
        var ator = me ? atual.exigir(Perfil.MEDICO, Perfil.PACIENTE) : atual.exigir(Perfil.ADMIN);
        if (inicio != null && fim != null && inicio.isAfter(fim))
            throw erro(400, "Periodo invalido");
        Specification<Agendamento> filtro = (r, q, b) -> b.conjunction();
        if (me)
            filtro =
                    filtro.and(
                            (r, q, b) ->
                                    ator.getPerfil() == Perfil.PACIENTE
                                            ? b.equal(r.get("paciente").get("id"), ator.getId())
                                            : b.equal(
                                                    r.get("medico").get("usuario").get("id"),
                                                    ator.getId()));
        if (status != null) filtro = filtro.and((r, q, b) -> b.equal(r.get("status"), status));
        if (medicoId != null)
            filtro = filtro.and((r, q, b) -> b.equal(r.get("medico").get("id"), medicoId));
        if (pacienteId != null)
            filtro = filtro.and((r, q, b) -> b.equal(r.get("paciente").get("id"), pacienteId));
        if (inicio != null)
            filtro =
                    filtro.and(
                            (r, q, b) ->
                                    b.greaterThanOrEqualTo(
                                            r.get("inicio"),
                                            inicio.atStartOfDay(ZoneId.of("America/Sao_Paulo"))
                                                    .toOffsetDateTime()));
        if (fim != null)
            filtro =
                    filtro.and(
                            (r, q, b) ->
                                    b.lessThan(
                                            r.get("inicio"),
                                            fim.plusDays(1)
                                                    .atStartOfDay(ZoneId.of("America/Sao_Paulo"))
                                                    .toOffsetDateTime()));
        var resultado = consultas.findAll(filtro, page);
        var historico = historicos.consultar(resultado.getContent().stream().map(Agendamento::getId).toList());
        return Pagina.from(resultado.map(a -> AgendamentoResponse.from(a, historico.getOrDefault(a.getId(), java.util.List.of()))));
    }

    @Transactional
    public AgendamentoResponse reagendar(long id, ReagendarAgendamentoRequest r) {
        var ator = atual.exigir(Perfil.ADMIN, Perfil.PACIENTE);
        var a = bloquear(id);
        autorizar(a, ator);
        prazo(a, ator);
        habilitarPaciente(a.getPaciente());
        var slot = agendas.reservarHorario(a.getMedico().getId(), r.inicio(), a.getId());
        a.setInicio(slot.inicio());
        a.setFim(slot.fim());
        consultas.flush();
        outbox.registrar(a, "CONSULTA_REAGENDADA", ator.getId(), r.motivo());
        return resposta(a);
    }

    @Transactional
    public AgendamentoResponse cancelar(long id, CancelarAgendamentoRequest r) {
        var ator = atual.obter();
        var a = bloquear(id);
        autorizar(a, ator);
        prazo(a, ator);
        a.setStatus(StatusAgendamento.CANCELADA);
        a.setCanceladoEm(OffsetDateTime.now(clock));
        a.setCanceladoPor(ator);
        a.setMotivoCancelamento(r.motivo());
        consultas.flush();
        outbox.registrar(a, "CONSULTA_CANCELADA", ator.getId());
        return resposta(a);
    }

    @Transactional
    public AgendamentoResponse concluir(long id) {
        var ator = atual.exigir(Perfil.ADMIN, Perfil.MEDICO);
        var a = bloquear(id);
        autorizar(a, ator);
        if (a.getStatus() == StatusAgendamento.CANCELADA) throw erro(409, "Consulta cancelada");
        if (a.getFim().isAfter(OffsetDateTime.now(clock)))
            throw erro(422, "Aguarde o termino da consulta");
        if (a.getStatus() != StatusAgendamento.CONCLUIDA) {
            a.setStatus(StatusAgendamento.CONCLUIDA);
            a.setConcluidoEm(OffsetDateTime.now(clock));
            a.setConcluidoPor(ator);
            consultas.flush();
        }
        return resposta(a);
    }

    private AgendamentoResponse resposta(Agendamento a) {
        return AgendamentoResponse.from(a, historicos.consultar(java.util.List.of(a.getId())).getOrDefault(a.getId(), java.util.List.of()));
    }

    private void habilitarPaciente(Usuario u) {
        if (u.getPerfil() != Perfil.PACIENTE
                || !u.isAtivo()
                || u.getAtivadoEm() == null
                || u.getGoogleSub() == null)
            throw erro(422, "Paciente deve estar ativo e com cadastro ativado pelo Google");
    }

    private void prazo(Agendamento a, Usuario ator) {
        var agora = OffsetDateTime.now(clock);
        if (a.getStatus() != StatusAgendamento.AGENDADA
                || !a.getInicio().isAfter(agora)
                || (ator.getPerfil() == Perfil.PACIENTE
                        && agora.isAfter(a.getInicio().minusHours(24))))
            throw erro(422, "Alteracao indisponivel; fale com a clinica");
    }

    private Agendamento encontrar(long id) {
        return consultas.findById(id).orElseThrow(() -> erro(404, "Consulta nao encontrada"));
    }

    private Agendamento bloquear(long id) {
        // Projeção escalar evita carregar uma versão antiga da consulta antes de aguardar o médico.
        long medico =
                consultas.medicoId(id).orElseThrow(() -> erro(404, "Consulta nao encontrada"));
        medicos.buscarPorIdComBloqueio(medico).orElseThrow();
        return consultas.bloquear(id).orElseThrow(() -> erro(404, "Consulta nao encontrada"));
    }

    private void autorizar(Agendamento a, Usuario u) {
        if (u.getPerfil() == Perfil.ADMIN) return;
        if (u.getPerfil() == Perfil.PACIENTE && a.getPaciente().getId() == u.getId()) return;
        if (u.getPerfil() == Perfil.MEDICO
                && a.getMedico().getUsuario() != null
                && a.getMedico().getUsuario().getId() == u.getId()) return;
        throw erro(404, "Consulta nao encontrada");
    }

    private ResponseStatusException erro(int status, String texto) {
        return new ResponseStatusException(HttpStatus.valueOf(status), texto);
    }
}
