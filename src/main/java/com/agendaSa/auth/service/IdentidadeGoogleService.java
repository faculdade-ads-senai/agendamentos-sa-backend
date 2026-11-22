package com.agendaSa.auth.service;

import com.agendaSa.convites.repository.ConviteRepository;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;

@Service
public class IdentidadeGoogleService {
    private final UsuarioRepository usuarios;
    private final ConviteRepository convites;
    public IdentidadeGoogleService(UsuarioRepository usuarios, ConviteRepository convites) {
        this.usuarios = usuarios;
        this.convites = convites;
    }

    @Transactional
    public Usuario autenticar(OidcUser google, String conviteHash) {
        // Somente claims do ID token já validado pelo Spring, nunca dados enviados pelo cliente.
        var token = google.getIdToken();
        String sub = token.getSubject();
        String email = token.getEmail();

        if (!Boolean.TRUE.equals(token.getEmailVerified()) || sub == null || sub.isBlank() || email == null) throw negado();
        if (conviteHash != null) {
            long id = convites.usuarioDoToken(conviteHash).orElseThrow(IdentidadeGoogleService::negado);
            Usuario usuario = usuarios.lockById(id).orElseThrow(IdentidadeGoogleService::negado);
            var convite = convites.findByTokenHash(conviteHash).orElseThrow(IdentidadeGoogleService::negado);
            if (!convite.valido(OffsetDateTime.now()) || !usuario.isAtivo() || usuario.isMaster()
                    || usuario.getAtivadoEm() != null || usuario.getGoogleSub() != null
                    || !usuario.getEmail().equalsIgnoreCase(email) || usuarios.findByGoogleSub(sub).isPresent()) throw negado();
            usuario.setGoogleSub(sub);
            usuario.setAtivadoEm(OffsetDateTime.now());
            convite.utilizar(OffsetDateTime.now());
            usuarios.flush(); // vínculo e consumo confirmados na mesma transação
            return usuario;
        }
        var vinculado = usuarios.findByGoogleSub(sub);
        if (vinculado.isPresent()) {
            Usuario usuario = usuarios.lockById(vinculado.get().getId()).orElseThrow(IdentidadeGoogleService::negado);
            if (!usuario.isAtivo() || usuario.getAtivadoEm() == null) throw negado();
            return usuario;
        }
        // Única exceção ao convite é o Master previamente provisionado.
        long id = usuarios.findByEmailIgnoreCase(email).filter(Usuario::isMaster)
                .map(Usuario::getId).orElseThrow(IdentidadeGoogleService::negado);
        Usuario master = usuarios.lockById(id).orElseThrow(IdentidadeGoogleService::negado);
        if (!master.isMaster() || !master.isAtivo() || master.getGoogleSub() != null
                || !master.getEmail().equalsIgnoreCase(email)) throw negado();
        master.setGoogleSub(sub);
        master.setAtivadoEm(OffsetDateTime.now());
        usuarios.flush();
        return master;
    }
    public static OAuth2AuthenticationException negado() {
        return new OAuth2AuthenticationException(new OAuth2Error("access_denied"), "Não foi possível autorizar o acesso.");
    }
}