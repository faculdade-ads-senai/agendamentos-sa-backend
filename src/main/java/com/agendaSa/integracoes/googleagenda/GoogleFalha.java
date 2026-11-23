package com.agendaSa.integracoes.googleagenda;

/** Apenas codigos estaveis; nunca incluir resposta remota, credenciais ou dados pessoais. */
public class GoogleFalha extends RuntimeException {
    private final String codigo;
    private final boolean permanente;
    private final long retryAfter;

    public GoogleFalha(String c, boolean p) {
        this(c, p, 0);
    }

    public GoogleFalha(String c, boolean p, long r) {
        super(c);
        codigo = c;
        permanente = p;
        retryAfter = r;
    }

    public String codigo() {
        return codigo;
    }

    public boolean permanente() {
        return permanente;
    }

    public long retryAfter() {
        return retryAfter;
    }
}
