package com.agendaSa.outbox;

import com.agendaSa.integracoes.googleagenda.CalendarSync;
import com.agendaSa.notificacoes.NotificacaoService;

import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "app.outbox.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class OutboxWorker {
    private final EntregaStore store;
    private final NotificacaoService notificacoes;
    private final CalendarSync calendar;

    public OutboxWorker(EntregaStore s, NotificacaoService n, CalendarSync c) {
        store = s;
        notificacoes = n;
        calendar = c;
    }

    @Scheduled(fixedDelayString = "${app.outbox.interval-ms:1000}")
    public void processar() {
        for (var e : store.reivindicar()) {
            try {
                if (!store.vigente(e)) continue;
                if (e.consumidor().equals("NOTIFICACAO")) notificacoes.entregar(e);
                else calendar.sincronizar(e);
                store.concluir(e);
            } catch (com.agendaSa.integracoes.googleagenda.GoogleFalha ex) {
                store.falhar(e, ex.permanente(), ex.codigo(), ex.retryAfter());
            } catch (Exception ex) {
                store.falhar(e, false, "processamento_indisponivel", 0);
            }
        }
    }
}
