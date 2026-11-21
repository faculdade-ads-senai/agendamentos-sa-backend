package com.agendaSa.medicos.controller.v1;

import com.agendaSa.medicos.dto.AtualizarMedicoRequest;
import com.agendaSa.medicos.dto.MedicoRequest;
import com.agendaSa.medicos.dto.MedicoResponse;
import com.agendaSa.medicos.service.MedicoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/medicos")
public class MedicoController {
    private final MedicoService medicoService;

    public MedicoController(MedicoService medicoService) {
        this.medicoService = medicoService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MedicoResponse cadastrar(@Valid @RequestBody MedicoRequest medicoRequest) {
        return medicoService.cadastrar(medicoRequest);
    }

    @GetMapping("/{id}")
    public MedicoResponse buscar(@PathVariable Long id) {
        return medicoService.buscar(id);
    }

    //Get medicos paginados com filtros

    @PatchMapping("/{id}")
    public MedicoResponse atualizar(@PathVariable Long id, @Valid @RequestBody AtualizarMedicoRequest request) {
        return medicoService.atualizar(id, request);
    }

}
