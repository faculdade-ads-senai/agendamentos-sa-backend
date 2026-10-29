package com.agendaSa.usuarios.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record UsuarioPageResponse(List<UsuarioResponse> content, int page, int size,
                                   long totalElements, int totalPages) {
    public static UsuarioPageResponse from(Page<UsuarioResponse> pagina) {
        return new UsuarioPageResponse(pagina.getContent(), pagina.getNumber(), pagina.getSize(),
                pagina.getTotalElements(), pagina.getTotalPages());
    }
}
