package com.agendaSa.convites.controller;

import com.agendaSa.auth.config.SecurityConfig;
import com.agendaSa.convites.dto.ConviteResponse;
import com.agendaSa.convites.service.ConviteService;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import jakarta.servlet.http.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.List;

@RestController
public class ConviteController {
    private final ConviteService service;
    private final UsuarioRepository usuarios;
    @org.springframework.beans.factory.annotation.Value("${app.frontend-url}")
    private String frontendUrl;
    @org.springframework.beans.factory.annotation.Value("${app.convites.base-url}")
    private String publicBackendUrl;

    public ConviteController(ConviteService service, UsuarioRepository usuarios) {
        this.service = service; this.usuarios = usuarios;
        }

    @PostMapping("/api/v1/usuarios/{usuarioId}/convites")
    public ResponseEntity<ConviteResponse> emitir(@PathVariable long usuarioId, @AuthenticationPrincipal OidcUser google) {
        long administradorId = usuarios.findByGoogleSub(google.getSubject()).orElseThrow().getId();
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(service.emitir(usuarioId, administradorId));
    }


    @GetMapping("/api/v1/usuarios/{usuarioId}/convites")
    public List<ConviteResponse> listar(@PathVariable long usuarioId) {
         return service.listar(usuarioId);
         }
    @DeleteMapping("/api/v1/usuarios/{usuarioId}/convites/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)

    public void revogar(@PathVariable long usuarioId, @PathVariable long id, @AuthenticationPrincipal OidcUser google) {
        long administradorId = usuarios.findByGoogleSub(google.getSubject()).orElseThrow().getId();
        service.revogar(usuarioId, id, administradorId);
        }

    @GetMapping("/convite/{token}")
    public void abrir(@PathVariable String token, HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        String hash;
        try { hash = service.validarToken(token); }
        catch (org.springframework.web.server.ResponseStatusException ex) {
            response.sendRedirect(org.springframework.web.util.UriComponentsBuilder.fromUriString(frontendUrl)
                    .replaceQueryParam("auth_error", "invite_invalid").build().toUriString());
            return;
        }
        request.getSession().setAttribute(SecurityConfig.CONVITE_PENDENTE, hash);
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        // Keep invitation and OAuth session cookies on the configured public origin.
        response.sendRedirect(org.springframework.web.util.UriComponentsBuilder.fromUriString(publicBackendUrl)
                .replacePath("/oauth2/authorization/google").replaceQuery(null).fragment(null)
                .build().toUriString());
    }
}
