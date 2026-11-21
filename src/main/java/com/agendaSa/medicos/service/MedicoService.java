package com.agendaSa.medicos.service;

import com.agendaSa.medicos.dto.AtualizarMedicoRequest;
import com.agendaSa.medicos.dto.MedicoRequest;
import com.agendaSa.medicos.dto.MedicoResponse;
import com.agendaSa.medicos.entity.Medico;
import com.agendaSa.medicos.exception.MedicoNaoEncontradoException;
import com.agendaSa.medicos.repository.MedicoRepository;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class MedicoService {
    private final MedicoRepository medicoRepository;
    private final UsuarioRepository usuarioRepository;

    public MedicoService(MedicoRepository medicoRepository, UsuarioRepository usuarioRepository) {
        this.medicoRepository = medicoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional
    public MedicoResponse cadastrar(MedicoRequest medicoRequest) {
        Usuario usuario = usuarioRepository.findById(medicoRequest.usuarioId())
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado"));

        if (medicoRepository.existsByUsuario_Id(medicoRequest.usuarioId())) {
            throw new IllegalArgumentException("Usuário já possui cadastro de médico");
        }

        if (usuario.getPerfil() != Perfil.MEDICO) {
            throw new IllegalArgumentException("Usuário deve possuir perfil de médico");
        }

        if (!usuario.isAtivo()) {
            throw new IllegalArgumentException("Usuário está inativo");
        }

        String crm = medicoRequest.crm().strip();
        String ufCrm = medicoRequest.ufCrm().strip().toUpperCase(Locale.ROOT);

        boolean crmJaCadastrado = medicoRepository.existsByCrmAndUfCrm(crm, ufCrm);
        if (crmJaCadastrado) {
            throw new IllegalArgumentException("CRM já cadastrado nesta UF");
        }

        Medico medico = new Medico();
        medico.setUsuario(usuario);
        medico.setCrm(crm);
        medico.setUfCrm(ufCrm);
        medico.setEspecialidade(medicoRequest.especialidade().strip());

        Medico medicoSalvo = medicoRepository.save(medico);

        return paraResponse(medicoSalvo);
    }

    @Transactional(readOnly = true)
    public MedicoResponse buscar(Long id) {
        Medico medicoBusca = medicoRepository.findById(id)
                .orElseThrow(() -> new MedicoNaoEncontradoException(id));

        return paraResponse(medicoBusca);
    }

    @Transactional
    public MedicoResponse atualizar(Long id, AtualizarMedicoRequest request) {
        Medico medico = medicoRepository.findById(id)
                .orElseThrow(() -> new MedicoNaoEncontradoException(id));

        String crm = medico.getCrm();
        String ufCrm = medico.getUfCrm();

        if (request.crm() != null) {
            crm = request.crm().strip();

            if (crm.isEmpty() || crm.length() > 20) {
                throw new IllegalArgumentException(
                        "CRM deve ter entre 1 e 20 caracteres");
            }
        }

        if (request.ufCrm() != null) {
            ufCrm = request.ufCrm().strip().toUpperCase(Locale.ROOT);

            if (!ufCrm.matches("[A-Z]{2}")) {
                throw new IllegalArgumentException(
                        "UF do CRM deve conter duas letras");
            }
        }

        boolean crmOuUfAlterados =
                !crm.equals(medico.getCrm())
                        || !ufCrm.equals(medico.getUfCrm());

        if (crmOuUfAlterados
                && medicoRepository.existsByCrmAndUfCrm(crm, ufCrm)) {
            throw new IllegalArgumentException("CRM já cadastrado nesta UF");
        }

        if (request.especialidade() != null) {
            String especialidade = request.especialidade().strip();

            if (especialidade.isEmpty() || especialidade.length() > 100) {
                throw new IllegalArgumentException(
                        "Especialidade deve ter entre 1 e 100 caracteres");
            }

            medico.setEspecialidade(especialidade);
        }

        medico.setCrm(crm);
        medico.setUfCrm(ufCrm);

        if (request.ativo() != null) {
            medico.setAtivo(request.ativo());
        }

        return paraResponse(medico);
    }

    private MedicoResponse paraResponse(Medico medico) {
        return new MedicoResponse(
                medico.getId(),
                medico.getUsuario().getId(),
                medico.getUsuario().getNome(),
                medico.getCrm(),
                medico.getUfCrm(),
                medico.getEspecialidade(),
                medico.isAtivo());
    }
}
