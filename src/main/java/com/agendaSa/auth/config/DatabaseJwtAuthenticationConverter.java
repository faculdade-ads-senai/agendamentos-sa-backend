package com.agendaSa.auth.config;

import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class DatabaseJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final UsuarioRepository repository;

    public DatabaseJwtAuthenticationConverter(UsuarioRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public AbstractAuthenticationToken convert(Jwt jwt) {
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw invalidToken();
        }
        var usuario = repository.findById(id).filter(user -> user.isAtivo()).orElseThrow(this::invalidToken);
        return UsernamePasswordAuthenticationToken.authenticated(UsuarioResponse.from(usuario), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name())));
    }

    private OAuth2AuthenticationException invalidToken() {
        return new OAuth2AuthenticationException(new OAuth2Error("invalid_token"), "Sessão inválida ou expirada.");
    }
}
