package com.agendaSa.integracoes.googleagenda;

import java.util.Map;

public interface GoogleGateway {
    Map<String, Object> trocarCodigo(String code, String verifier);

    Map<String, Object> renovar(String refresh);

    void revogar(String refresh);

    Map<String, Object> evento(String access, String id);

    void criar(String access, Map<String, Object> event);

    void atualizar(String access, String id, String etag, Map<String, Object> changes);

    void excluir(String access, String id, String etag);
}
