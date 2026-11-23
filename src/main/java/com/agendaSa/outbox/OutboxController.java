package com.agendaSa.outbox;

import jakarta.validation.constraints.Positive;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/outbox")
public class OutboxController {
    private final EntregaStore store;

    public OutboxController(EntregaStore s) {
        store = s;
    }

    @PostMapping("/{entregaId}/reprocessamento")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void reprocessar(@PathVariable @Positive long entregaId) {
        store.reprocessar(entregaId);
    }
}
