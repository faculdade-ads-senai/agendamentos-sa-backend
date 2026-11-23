package com.agendaSa.medicos.controller.v1;

import com.agendaSa.medicos.dto.*;
import com.agendaSa.medicos.service.MedicoService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/medicos")
public class MedicoController {
    private final MedicoService medicoService;

    public MedicoController(MedicoService medicoService) {
        this.medicoService = medicoService;
    }

    @PostMapping
    public ResponseEntity<MedicoResponse> cadastrar(@Valid @RequestBody MedicoRequest request) {
        MedicoResponse medico = medicoService.cadastrar(request);
        var location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(medico.id())
                        .toUri();
        return ResponseEntity.created(location).body(medico);
    }

    @GetMapping("/{id}")
    public MedicoResponse buscar(@PathVariable @Positive Long id) {
        return medicoService.buscar(id);
    }

    @GetMapping
    public MedicoPageResponse listar(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) @Size(max = 100) String especialidade,
            Authentication authentication) {
        boolean administrador =
                authentication.getAuthorities().stream()
                        .anyMatch(permissao -> permissao.getAuthority().equals("ROLE_ADMIN"));
        return medicoService.listar(
                ativo, especialidade, PageRequest.of(page, size, Sort.by("id")), administrador);
    }

    @PatchMapping("/{id}")
    public MedicoResponse atualizar(
            @PathVariable @Positive Long id, @Valid @RequestBody AtualizarMedicoRequest request) {
        return medicoService.atualizar(id, request);
    }
}
