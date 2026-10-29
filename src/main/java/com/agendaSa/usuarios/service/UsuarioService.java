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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UsuarioService {
    private final UsuarioRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(UsuarioRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UsuarioResponse criar(CriarUsuarioRequest request) {
        if (repository.existsByEmailIgnoreCase(request.email())) {
            throw new EmailDuplicadoException();
        }
        Usuario usuario = new Usuario();
        usuario.setNome(request.nome());
        usuario.setEmail(request.email());
        usuario.setSenha(passwordEncoder.encode(request.senha()));
        usuario.setPerfil(request.perfil());
        usuario.setAtivo(true);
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
        Usuario usuario = encontrar(id);
        if (repository.existsByEmailIgnoreCaseAndIdNot(request.email(), id)) {
            throw new EmailDuplicadoException();
        }
        usuario.setNome(request.nome());
        usuario.setEmail(request.email());
        usuario.setPerfil(request.perfil());
        usuario.setAtivo(request.ativo());
        if (request.senha() != null) {
            usuario.setSenha(passwordEncoder.encode(request.senha()));
        }
        return UsuarioResponse.from(salvar(usuario));
    }

    @Transactional
    public void desativar(long id) {
        Usuario usuario = encontrar(id);
        if (usuario.isAtivo()) {
            usuario.setAtivo(false);
            salvar(usuario);
        }
    }

    private Usuario encontrar(long id) {
        return repository.findById(id).orElseThrow(() -> new UsuarioNaoEncontradoException(id));
    }

    private Usuario salvar(Usuario usuario) {
        try {
            return repository.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException exception) {
            for (Throwable causa = exception; causa != null; causa = causa.getCause()) {
                if (causa instanceof ConstraintViolationException constraint
                        && "uk_usuario_email_normalizado".equals(constraint.getConstraintName())) {
                    throw new EmailDuplicadoException();
                }
            }
            throw exception;
        }
    }
}
