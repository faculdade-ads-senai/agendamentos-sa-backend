package com.agendaSa.usuarios.controller.v1;

import com.agendaSa.usuarios.dto.DadosPessoaisResponse;
import com.agendaSa.usuarios.service.*;
import jakarta.validation.constraints.Min;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/usuarios")
public class DadosPessoaisController {
    private final DadosPessoaisService dados;
    private final MeuUsuarioService meu;
    public DadosPessoaisController(DadosPessoaisService dados, MeuUsuarioService meu) { this.dados = dados; this.meu = meu; }
    @GetMapping("/{id}/dados-pessoais")
    public ResponseEntity<DadosPessoaisResponse> consultar(@PathVariable @Min(1) long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(dados.consultar(id));
    }
    @GetMapping("/me/dados-pessoais")
    public ResponseEntity<DadosPessoaisResponse> proprio(@AuthenticationPrincipal OidcUser google) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(meu.dadosPessoais(google.getSubject()));
    }
}
