package com.agendaSa.agendas.controller.v1;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.service.AgendaService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/medicos/{medicoId}")
public class AgendaController {
    private final AgendaService service;

    public AgendaController(AgendaService service) {
        this.service = service;
    }

    @GetMapping("/agenda")
    public AgendaMedicoResponse consultar(@PathVariable @Positive Long medicoId) {
        return service.consultar(medicoId);
    }

    @PutMapping("/agenda")
    public AgendaMedicoResponse substituir(
            @PathVariable @Positive Long medicoId,
            @Valid @RequestBody AgendaMedicoRequest request) {
        return service.substituir(medicoId, request);
    }

    @GetMapping("/bloqueios")
    public List<BloqueioAgendaResponse> listarBloqueios(@PathVariable @Positive Long medicoId) {
        return service.listarBloqueios(medicoId);
    }

    @PostMapping("/bloqueios")
    @ResponseStatus(HttpStatus.CREATED)
    public BloqueioAgendaResponse criarBloqueio(
            @PathVariable @Positive Long medicoId,
            @Valid @RequestBody BloqueioAgendaRequest request) {
        return service.criarBloqueio(medicoId, request);
    }

    @DeleteMapping("/bloqueios/{bloqueioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativarBloqueio(
            @PathVariable @Positive Long medicoId, @PathVariable @Positive Long bloqueioId) {
        service.desativarBloqueio(medicoId, bloqueioId);
    }

    @GetMapping("/horarios-disponiveis")
    public List<HorarioDisponivelResponse> horariosDisponiveis(
            @PathVariable @Positive Long medicoId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return service.horariosDisponiveis(medicoId, data);
    }
}
