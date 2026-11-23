package com.agendaSa.outbox;

import java.util.UUID;

public record Entrega(
        long id,
        long eventoId,
        long consultaId,
        long versao,
        String tipo,
        Long ator,
        String consumidor,
        int tentativas,
        UUID dono) {}
