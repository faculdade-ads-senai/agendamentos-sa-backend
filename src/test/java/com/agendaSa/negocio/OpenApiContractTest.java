package com.agendaSa.negocio;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;

class OpenApiContractTest {
    @Test
    void contratoConsistenteComReferenciasLocaisResolvidas() throws Exception {
        Map<String, Object> doc =
                new org.yaml.snakeyaml.Yaml()
                        .load(
                                Files.readString(
                                        Path.of("../agendamentos-sa-docs/api/openapi.yaml")));
        assertThat(((Map<?, ?>) doc.get("info")).get("version")).isEqualTo("1.6.0");
        verificar(doc, doc);
        var paths = (Map<?, ?>) doc.get("paths");
        assertThat(paths.containsKey("/integracoes/google-agenda/callback")).isTrue();
        assertThat(paths.containsKey("/agendamentos/{agendamentoId}/conclusao")).isTrue();
        assertThat(paths.containsKey("/admin/outbox/{entregaId}/reprocessamento")).isTrue();
    }

    void verificar(Object node, Map<String, Object> root) {
        if (node instanceof Map<?, ?> m) {
            if (m.get("$ref") instanceof String ref) {
                assertThat(ref).startsWith("#/");
                Object value = root;
                for (String part : ref.substring(2).split("/")) {
                    assertThat(value).isInstanceOf(Map.class);
                    value = ((Map<?, ?>) value).get(part.replace("~1", "/").replace("~0", "~"));
                    assertThat(value).as(ref).isNotNull();
                }
            }
            m.values().forEach(v -> verificar(v, root));
        } else if (node instanceof List<?> list) list.forEach(v -> verificar(v, root));
    }
}
