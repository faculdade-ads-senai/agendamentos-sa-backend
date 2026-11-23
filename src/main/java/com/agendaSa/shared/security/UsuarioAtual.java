package com.agendaSa.shared.security;

import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UsuarioAtual {
    private final UsuarioRepository usuarios;

    public UsuarioAtual(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    public Usuario obter() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof OidcUser g))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return usuarios.findByGoogleSub(g.getSubject())
                .filter(u -> u.isAtivo() && u.getAtivadoEm() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public Usuario exigir(Perfil... perfis) {
        var u = obter();
        for (var p : perfis) if (u.getPerfil() == p) return u;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
