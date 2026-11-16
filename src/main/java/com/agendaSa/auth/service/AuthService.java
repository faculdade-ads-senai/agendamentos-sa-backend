package com.agendaSa.auth.service;

import com.agendaSa.auth.dto.LoginRequest;
import com.agendaSa.auth.dto.LoginResponse;
import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.nio.charset.StandardCharsets;

@Service
public class AuthService {
    public static final String ISSUER = "agenda-sa";
    public static final long TOKEN_SECONDS = 3600;
    private final UsuarioRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String dummyHash;

    public AuthService(UsuarioRepository repository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.dummyHash = passwordEncoder.encode("credencial-inexistente");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        var usuario = repository.findByEmailIgnoreCase(request.email()).orElse(null);
        boolean senhaValida = request.senha().getBytes(StandardCharsets.UTF_8).length <= 72
                && passwordEncoder.matches(request.senha(), usuario == null ? dummyHash : usuario.getSenha());
        if (usuario == null || !senhaValida || !usuario.isAtivo()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos.");
        }
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(ISSUER).subject(Long.toString(usuario.getId()))
                .issuedAt(now).expiresAt(now.plusSeconds(TOKEN_SECONDS)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", TOKEN_SECONDS, UsuarioResponse.from(usuario));
    }
}
