package com.agendaSa.usuarios.controller.v1;

import com.agendaSa.usuarios.dto.AtualizarMeuUsuarioRequest;
import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.service.MeuUsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/usuarios/me")
public class MeuUsuarioController {
    private final MeuUsuarioService service;
    public MeuUsuarioController(MeuUsuarioService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<UsuarioResponse> consultar(@AuthenticationPrincipal OidcUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.consultar(principal.getSubject()));
    }

    @PatchMapping
    public ResponseEntity<UsuarioResponse> atualizar(@AuthenticationPrincipal OidcUser principal,
            @Valid @RequestBody AtualizarMeuUsuarioRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.atualizar(principal.getSubject(), request));
    }
}
