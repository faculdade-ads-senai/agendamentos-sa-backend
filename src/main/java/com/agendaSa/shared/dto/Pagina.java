package com.agendaSa.shared.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record Pagina<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public static <T> Pagina<T> from(Page<T> p) {
        return new Pagina<>(
                p.getContent(),
                p.getNumber(),
                p.getSize(),
                p.getTotalElements(),
                p.getTotalPages());
    }
}
