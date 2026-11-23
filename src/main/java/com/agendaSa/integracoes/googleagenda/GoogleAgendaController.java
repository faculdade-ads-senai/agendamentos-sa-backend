package com.agendaSa.integracoes.googleagenda;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/integracoes/google-agenda")
public class GoogleAgendaController {
    private final CalendarOAuthService service;

    public GoogleAgendaController(CalendarOAuthService s) {
        service = s;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.status());
    }

    @GetMapping("/conectar")
    public ResponseEntity<Void> conectar(HttpServletRequest r) {
        return ResponseEntity.status(302)
                .cacheControl(CacheControl.noStore())
                .location(URI.create(service.iniciar(r.getSession())))
                .build();
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            HttpServletRequest r,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String error) {
        String result = "conectado";
        try {
            if (r.getSession(false) == null) throw new GoogleFalha("consentimento_invalido", true);
            service.concluir(r.getSession(false), state, code, error);
        } catch (GoogleFalha e) {
            result = e.codigo();
        }
        return ResponseEntity.status(302)
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .location(URI.create(service.retorno(result)))
                .build();
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desconectar() {
        service.desconectar();
    }

    @PostMapping("/reprocessamento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reprocessar() {
        service.reprocessar();
    }
}
