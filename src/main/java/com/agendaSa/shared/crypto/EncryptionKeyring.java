package com.agendaSa.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

import javax.crypto.Cipher;
import javax.crypto.spec.*;

/** Envelope compat?vel com dados pessoais v1; chaves e AAD definidos por finalidade. */
public final class EncryptionKeyring {
    private final Map<String, byte[]> keys = new HashMap<>();
    private final String version;
    private final SecureRandom random = new SecureRandom();

    public EncryptionKeyring(String active, String version, String previous) {
        this.version = version;
        try {
            if (version == null || !version.matches("[A-Za-z0-9_-]{1,40}"))
                throw new IllegalArgumentException();
            keys.put(version, key(active));
            for (var e :
                    org.springframework.boot.json.JsonParserFactory.getJsonParser()
                            .parseMap(previous == null ? "{}" : previous)
                            .entrySet()) {
                if (!e.getKey().matches("[A-Za-z0-9_-]{1,40}") || keys.containsKey(e.getKey()))
                    throw new IllegalArgumentException();
                keys.put(e.getKey(), key((String) e.getValue()));
            }
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Configure um chaveiro de criptografia valido para a integra??o");
        }
    }

    private byte[] key(String value) {
        byte[] k = Base64.getDecoder().decode(value);
        if (k.length != 32) throw new IllegalArgumentException();
        return k;
    }

    public String encrypt(String context, String value) {
        if (value == null) return null;
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            var c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(keys.get(version), "AES"),
                    new GCMParameterSpec(128, nonce));
            c.updateAAD((context + ":" + version).getBytes(StandardCharsets.UTF_8));
            var b = Base64.getUrlEncoder().withoutPadding();
            return "v1:"
                    + version
                    + ":"
                    + b.encodeToString(nonce)
                    + ":"
                    + b.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new DadosProtegidosException();
        }
    }

    public String decrypt(String context, String value) {
        if (value == null) return null;
        try {
            var p = value.split(":", -1);
            if (p.length != 4 || !p[0].equals("v1") || !keys.containsKey(p[1]))
                throw new IllegalArgumentException();
            byte[] n = Base64.getUrlDecoder().decode(p[2]);
            if (n.length != 12) throw new IllegalArgumentException();
            var c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(keys.get(p[1]), "AES"),
                    new GCMParameterSpec(128, n));
            c.updateAAD((context + ":" + p[1]).getBytes(StandardCharsets.UTF_8));
            return new String(
                    c.doFinal(Base64.getUrlDecoder().decode(p[3])), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new DadosProtegidosException();
        }
    }
}
