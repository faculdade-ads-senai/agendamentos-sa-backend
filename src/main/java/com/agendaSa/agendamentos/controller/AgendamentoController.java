package com.agendaSa.agendamentos.controller;

import com.agendaSa.agendamentos.dto.*;
import com.agendaSa.agendamentos.model.StatusAgendamento;
import com.agendaSa.agendamentos.service.AgendamentoService;
import com.agendaSa.shared.dto.Pagina;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.data.domain.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/agendamentos")
public class AgendamentoController {
    private final AgendamentoService service;

    public AgendamentoController(AgendamentoService s) {
        service = s;
    }

    @PostMapping
    public ResponseEntity<AgendamentoResponse> criar(
            @Valid @RequestBody CriarAgendamentoRequest r) {
        var a = service.criar(r);
        return ResponseEntity.created(java.net.URI.create("/api/v1/agendamentos/" + a.id()))
                .body(a);
    }

    @GetMapping("/{id}")
    public AgendamentoResponse buscar(@PathVariable @Positive long id) {
        return service.buscar(id);
    }

    @GetMapping
    public Pagina<AgendamentoResponse> listar(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) StatusAgendamento status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate fim,
            @RequestParam(required = false) @Positive Long medicoId,
            @RequestParam(required = false) @Positive Long pacienteId) {
        return service.listar(
                false,
                PageRequest.of(page, size, Sort.by("inicio").descending().and(Sort.by("id"))),
                status,
                inicio,
                fim,
                medicoId,
                pacienteId);
    }

    @GetMapping("/me")
    public Pagina<AgendamentoResponse> minhas(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) StatusAgendamento status) {
        return service.listar(
                true,
                PageRequest.of(page, size, Sort.by("inicio").descending().and(Sort.by("id"))),
                status,
                null,
                null,
                null,
                null);
    }

    @PatchMapping("/{id}/reagendamento")
    public AgendamentoResponse reagendar(
            @PathVariable @Positive long id, @Valid @RequestBody ReagendarAgendamentoRequest r) {
        return service.reagendar(id, r);
    }

    @PatchMapping("/{id}/cancelamento")
    public AgendamentoResponse cancelar(
            @PathVariable @Positive long id, @Valid @RequestBody CancelarAgendamentoRequest r) {
        return service.cancelar(id, r);
    }

    @PatchMapping("/{id}/conclusao")
    public AgendamentoResponse concluir(@PathVariable @Positive long id) {
        return service.concluir(id);
    }
}
