package com.agendaSa.medicos.service;

import com.agendaSa.medicos.dto.*;
import com.agendaSa.medicos.exception.MedicoNaoEncontradoException;
import com.agendaSa.medicos.model.Medico;
import com.agendaSa.medicos.repository.MedicoRepository;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
@Validated
public class MedicoService {
    private final MedicoRepository medicoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EntityManager entityManager;
    private final com.agendaSa.usuarios.service.UsuarioService usuarios;

    public MedicoService(
            MedicoRepository medicoRepository,
            UsuarioRepository usuarioRepository,
            EntityManager entityManager,
            com.agendaSa.usuarios.service.UsuarioService usuarios) {
        this.usuarios = usuarios;
        this.medicoRepository = medicoRepository;
        this.usuarioRepository = usuarioRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public MedicoResponse cadastrar(@Valid MedicoRequest request) {
        if (medicoRepository.existsByCrmAndUfCrm(request.crm(), request.ufCrm()))
            throw conflito("CRM ja cadastrado nesta UF");
        Usuario usuario;
        if (request.usuarioId() != null) usuario = vincular(request.usuarioId());
        else {
            var novo =
                    usuarios.criar(
                            new com.agendaSa.usuarios.dto.CriarUsuarioRequest(
                                    request.nome(),
                                    request.email(),
                                    Perfil.MEDICO,
                                    request.dadosPessoais()));
            usuario = usuarioRepository.findById(novo.id()).orElseThrow();
        }
        Medico medico = new Medico();
        medico.setNome(null);
        medico.setCrm(request.crm());
        medico.setUfCrm(request.ufCrm());
        medico.setEspecialidade(request.especialidade());
        try {
            medico.setUsuario(usuario);
            medico = medicoRepository.saveAndFlush(medico);
        } catch (DataIntegrityViolationException exception) {
            throw traduzirConflito(exception);
        }
        entityManager.refresh(medico);
        return paraResponse(medico);
    }

    @Transactional(readOnly = true)
    public MedicoResponse buscar(Long id) {
        return paraResponse(encontrar(id));
    }

    @Transactional(readOnly = true)
    public MedicoPageResponse listar(
            Boolean ativo, String especialidade, Pageable pageable, boolean administrador) {
        if (!administrador && Boolean.FALSE.equals(ativo)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Somente administradores podem listar médicos inativos");
        }
        Boolean filtroAtivo = administrador ? ativo : Boolean.TRUE;
        Specification<Medico> filtro = (raiz, consulta, construtor) -> construtor.conjunction();
        if (filtroAtivo != null) {
            filtro =
                    filtro.and(
                            (raiz, consulta, construtor) ->
                                    construtor.equal(raiz.get("ativo"), filtroAtivo));
        }
        if (especialidade != null && !especialidade.isBlank()) {
            String valor = especialidade.strip().toLowerCase(Locale.ROOT);
            filtro =
                    filtro.and(
                            (raiz, consulta, construtor) ->
                                    construtor.equal(
                                            construtor.lower(raiz.get("especialidade")), valor));
        }
        return MedicoPageResponse.from(
                medicoRepository.findAll(filtro, pageable).map(this::paraResponse));
    }

    @Transactional
    public MedicoResponse atualizar(Long id, @Valid AtualizarMedicoRequest request) {
        if (request.nome() == null
                && request.email() == null
                && request.crm() == null
                && request.ufCrm() == null
                && request.especialidade() == null
                && request.ativo() == null
                && request.usuarioId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe ao menos um campo");
        }
        Medico medico =
                medicoRepository
                        .buscarPorIdComBloqueio(id)
                        .orElseThrow(() -> new MedicoNaoEncontradoException(id));
        String crm = request.crm() == null ? medico.getCrm() : request.crm();
        String ufCrm = request.ufCrm() == null ? medico.getUfCrm() : request.ufCrm();
        if (medicoRepository.existsByCrmAndUfCrmAndIdNot(crm, ufCrm, id)) {
            throw conflito("CRM já cadastrado nesta UF");
        }
        if (request.usuarioId() != null) {
            if (medico.getUsuario() != null) throw conflito("Medico ja possui usuario vinculado");
            medico.setUsuario(vincular(request.usuarioId()));
            medico.setNome(null);
        }
        Usuario usuario = medico.getUsuario();
        if (request.nome() != null || request.email() != null) {
            if (usuario == null) throw conflito("Vincule o usuario antes de alterar a identidade");
            usuarios.atualizar(
                    usuario.getId(),
                    new com.agendaSa.usuarios.dto.AtualizarUsuarioRequest(
                            request.nome() == null ? usuario.getNome() : request.nome(),
                            request.email() == null ? usuario.getEmail() : request.email(),
                            usuario.getPerfil(),
                            usuario.isAtivo()));
        }
        medico.setCrm(crm);
        medico.setUfCrm(ufCrm);
        if (request.especialidade() != null) medico.setEspecialidade(request.especialidade());
        if (request.ativo() != null) medico.setAtivo(request.ativo());
        try {
            medicoRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw traduzirConflito(exception);
        }
        entityManager.refresh(medico);
        return paraResponse(medico);
    }

    private Usuario vincular(Long id) {
        Usuario usuario =
                usuarioRepository
                        .lockById(id)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "Usuario nao encontrado"));
        if (!usuario.isAtivo()
                || usuario.getPerfil() != Perfil.MEDICO
                || medicoRepository.existsByUsuario_Id(id))
            throw conflito("Usuario deve ser MEDICO ativo e sem ficha profissional");
        return usuario;
    }

    private Medico encontrar(Long id) {
        return medicoRepository
                .findById(id)
                .orElseThrow(() -> new MedicoNaoEncontradoException(id));
    }

    private ResponseStatusException conflito(String mensagem) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensagem);
    }

    private RuntimeException traduzirConflito(DataIntegrityViolationException exception) {
        for (Throwable causa = exception; causa != null; causa = causa.getCause()) {
            if (causa instanceof ConstraintViolationException constraint) {
                String nome = constraint.getConstraintName();
                if ("uk_medico_crm_uf".equals(nome)) return conflito("CRM já cadastrado nesta UF");
                if ("uk_usuario_email_normalizado".equals(nome))
                    return conflito("E-mail já cadastrado");
                if ("uk_medico_usuario".equals(nome))
                    return conflito("Usuário já vinculado a outro médico");
            }
        }
        return exception;
    }

    private MedicoResponse paraResponse(Medico medico) {
        Usuario usuario = medico.getUsuario();
        return new MedicoResponse(
                medico.getId(),
                usuario == null ? null : usuario.getId(),
                usuario == null ? medico.getNome() : usuario.getNome(),
                usuario == null ? null : usuario.getEmail(),
                medico.getCrm(),
                medico.getUfCrm(),
                medico.getEspecialidade(),
                medico.isAtivo(),
                medico.getCriadoEm(),
                medico.getAtualizadoEm());
    }
}
