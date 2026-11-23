package com.agendaSa.notificacoes;

import com.agendaSa.shared.dto.Pagina;

import jakarta.validation.constraints.*;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notificacoes")
public class NotificacaoController {
    private final NotificacaoService service;

    public NotificacaoController(NotificacaoService s) {
        service = s;
    }

    @GetMapping("/me")
    public Pagina<NotificacaoService.Notificacao> minhas(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean somenteNaoLidas) {
        return service.minhas(page, size, somenteNaoLidas);
    }

    @PatchMapping("/{id}/leitura")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void ler(@PathVariable @Positive long id) {
        service.ler(id);
    }
}
