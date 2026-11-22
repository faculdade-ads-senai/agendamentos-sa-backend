package com.agendaSa.auth.controller;

import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UsuarioRepository usuarios;
    public AuthController(UsuarioRepository usuarios) { this.usuarios = usuarios; }
    @GetMapping("/me")
    public ResponseEntity<UsuarioResponse> me(Authentication authentication) {
        OidcUser google = (OidcUser) authentication.getPrincipal();
        var usuario = usuarios.findByGoogleSub(google.getSubject()).orElseThrow();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UsuarioResponse.from(usuario));
    }
    @GetMapping("/status")
    public ResponseEntity<Map<String, Boolean>> status(Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("autenticado", auth != null && auth.isAuthenticated()));
    }
    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("headerName", token.getHeaderName(), "token", token.getToken()));
    }
}