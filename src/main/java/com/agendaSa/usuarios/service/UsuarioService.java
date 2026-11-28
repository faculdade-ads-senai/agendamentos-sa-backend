package com.agendaSa.usuarios.service;

import com.agendaSa.usuarios.dto.AtualizarUsuarioRequest;
import com.agendaSa.usuarios.dto.CriarUsuarioRequest;
import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.exception.EmailDuplicadoException;
import com.agendaSa.usuarios.exception.UsuarioNaoEncontradoException;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.agendaSa.convites.repository.ConviteRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UsuarioService {
    private final UsuarioRepository repository;
    private final ConviteRepository convites;
    private final DadosPessoaisService dados;

    public UsuarioService(UsuarioRepository repository, ConviteRepository convites, DadosPessoaisService dados) {
        this.repository = repository;
        this.convites = convites;
        this.dados = dados;
    }

    @Transactional
    public UsuarioResponse criar(CriarUsuarioRequest request) {
        var pessoais = com.agendaSa.usuarios.validation.DadosPessoaisValidator.validar(request.dadosPessoais());
        if (repository.existsByEmailIgnoreCase(request.email())) {
            throw new EmailDuplicadoException();
        }
        Usuario usuario = new Usuario();
        usuario.setNome(request.nome());
        usuario.setEmail(request.email());
        usuario.setPerfil(request.perfil());
        usuario.setAtivo(true);
        salvar(usuario);
        dados.aplicar(usuario, pessoais);
        return UsuarioResponse.from(salvar(usuario));
    }

    public Page<UsuarioResponse> listar(Pageable pageable) {
        return repository.findAll(pageable).map(UsuarioResponse::from);
    }

    public UsuarioResponse buscar(long id) {
        return UsuarioResponse.from(encontrar(id));
    }

    @Transactional
    public UsuarioResponse atualizar(long id, AtualizarUsuarioRequest request) {
        Usuario usuario = repository.lockById(id).orElseThrow(() -> new UsuarioNaoEncontradoException(id));
        if (repository.existsByEmailIgnoreCaseAndIdNot(request.email(), id)) {
            throw new EmailDuplicadoException();
        }
        if (usuario.isMaster() && (!usuario.getEmail().equals(request.email())
                || usuario.getPerfil() != request.perfil() || !request.ativo())) throw protegido();
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof OidcUser google
                && google.getSubject().equals(usuario.getGoogleSub()) && usuario.getPerfil() != request.perfil()) throw protegido();
        if (!usuario.getEmail().equals(request.email())) {
            if (usuario.getGoogleSub() != null) throw protegido();
            Long administradorId = auth != null && auth.getPrincipal() instanceof OidcUser google
                    ? repository.findByGoogleSub(google.getSubject()).map(Usuario::getId).orElse(null) : null;
            var agora = java.time.OffsetDateTime.now();
            convites.findByUsuarioIdOrderByIdDesc(id).stream().filter(c -> c.getUtilizadoEm() == null).forEach(c -> c.revogar(administradorId, agora));
        }
        if (request.dadosPessoais() != null) dados.aplicar(usuario, request.dadosPessoais());
        usuario.setNome(request.nome());
        usuario.setEmail(request.email());
        usuario.setPerfil(request.perfil());
        usuario.setAtivo(request.ativo());

        return UsuarioResponse.from(salvar(usuario));
    }

    @Transactional
    public void desativar(long id) {
        Usuario usuario = repository.lockById(id).orElseThrow(() -> new UsuarioNaoEncontradoException(id));
        if (usuario.isMaster()) throw protegido();
        if (usuario.isAtivo()) {
            usuario.setAtivo(false);
            salvar(usuario);
        }
    }

    private ResponseStatusException protegido() { return new ResponseStatusException(HttpStatus.CONFLICT, "Alteração protegida de cadastro."); }

    private Usuario encontrar(long id) {
        return repository.findById(id).orElseThrow(() -> new UsuarioNaoEncontradoException(id));
    }

    private Usuario salvar(Usuario usuario) {
        try {
            return repository.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException exception) {
            for (Throwable causa = exception; causa != null; causa = causa.getCause()) {
                if (causa instanceof ConstraintViolationException constraint
                        && "uk_usuario_cpf_indice".equals(constraint.getConstraintName())) {
                    throw new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT, "CPF ja cadastrado.");
                }
                if (causa instanceof ConstraintViolationException constraint
                        && "uk_usuario_email_normalizado".equals(constraint.getConstraintName())) {
                    throw new EmailDuplicadoException();
                }
            }
            throw exception;
        }
    }
}
