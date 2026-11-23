package com.agendaSa.medicos.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record MedicoPageResponse(
        List<MedicoResponse> content, int page, int size, long totalElements, int totalPages) {
    public static MedicoPageResponse from(Page<MedicoResponse> pagina) {
        return new MedicoPageResponse(
                pagina.getContent(),
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages());
    }
}
