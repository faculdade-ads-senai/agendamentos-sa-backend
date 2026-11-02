package com.agendaSa.agendas.controller.v1;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.service.AgendaService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/medicos/{medicoId}")
@PreAuthorize("isAuthenticated()")
public class AgendaController {
    private final AgendaService service;

    public AgendaController(AgendaService service) {
        this.service = service;
    }

    @GetMapping("/agenda")
    public AgendaMedicoResponse consultar(@PathVariable @Min(1) Long medicoId) {
        return service.consultar(medicoId);
    }

    @PutMapping("/agenda")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMINISTRADOR','ADMINISTRADOR','ROLE_ADMIN','ADMIN')")
    public AgendaMedicoResponse substituir(
            @PathVariable @Min(1) Long medicoId, @Valid @RequestBody AgendaMedicoRequest r) {
        return service.substituir(medicoId, r);
    }

    @GetMapping("/bloqueios")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMINISTRADOR','ADMINISTRADOR','ROLE_ADMIN','ADMIN')")
    public List<BloqueioAgendaResponse> listarBloqueios(@PathVariable @Min(1) Long medicoId) {
        return service.listarBloqueios(medicoId);
    }

    @PostMapping("/bloqueios")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('ROLE_ADMINISTRADOR','ADMINISTRADOR','ROLE_ADMIN','ADMIN')")
    public BloqueioAgendaResponse criarBloqueio(
            @PathVariable @Min(1) Long medicoId, @Valid @RequestBody BloqueioAgendaRequest r) {
        return service.criarBloqueio(medicoId, r);
    }

    @DeleteMapping("/bloqueios/{bloqueioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyAuthority('ROLE_ADMINISTRADOR','ADMINISTRADOR','ROLE_ADMIN','ADMIN')")
    public void desativarBloqueio(
            @PathVariable @Min(1) Long medicoId, @PathVariable @Min(1) Long bloqueioId) {
        service.desativarBloqueio(medicoId, bloqueioId);
    }

    @GetMapping("/horarios-disponiveis")
    public List<HorarioDisponivelResponse> horarios(
            @PathVariable @Min(1) Long medicoId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return service.horarios(medicoId, data);
    }
}
