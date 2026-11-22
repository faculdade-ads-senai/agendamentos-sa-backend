package com.agendaSa.shared.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.stereotype.Service;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

@Service
public class DadosCryptoService {
    private final Map<String, byte[]> keys = new HashMap<>();
    private final String activeVersion;
    private final byte[] hmacKey;
    private final SecureRandom random = new SecureRandom();

    public DadosCryptoService(
            @Value("${app.data.encryption-key:}") String key,
            @Value("${app.data.key-version:}") String version,
            @Value("${app.data.hmac-key:}") String hmac,
            @Value("${app.data.previous-keys:{}}") String previous) {
        try {
            if (!version.matches("[A-Za-z0-9_-]{1,40}")) throw new IllegalArgumentException();
            activeVersion = version;
            hmacKey = decodeKey(hmac);
            keys.put(version, decodeKey(key));
            for (var entry : JsonParserFactory.getJsonParser().parseMap(previous).entrySet()) {
                if (!entry.getKey().matches("[A-Za-z0-9_-]{1,40}") || keys.containsKey(entry.getKey())
                        || !(entry.getValue() instanceof String encoded)) throw new IllegalArgumentException();
                keys.put(entry.getKey(), decodeKey(encoded));
            }
            for (var aes : keys.values()) if (MessageDigest.isEqual(aes, hmacKey)) throw new IllegalArgumentException();
        } catch (Exception ex) {
            throw new IllegalStateException("Configure chaves de dados validas e independentes e a versao ativa; consulte o guia de configuracao.");
        }
    }

    private static byte[] decodeKey(String value) {
        byte[] key = Base64.getDecoder().decode(value);
        if (key.length != 32) throw new IllegalArgumentException();
        return key;
    }

    public String encrypt(long usuarioId, String field, String value) {
        if (value == null) return null;
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keys.get(activeVersion), "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad(usuarioId, field, activeVersion));
            var encoder = Base64.getUrlEncoder().withoutPadding();
            return "v1:" + activeVersion + ":" + encoder.encodeToString(nonce) + ":"
                    + encoder.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) { throw new DadosProtegidosException(); }
    }

    public String decrypt(long usuarioId, String field, String envelope) {
        if (envelope == null) return null;
        try {
            String[] parts = envelope.split(":", -1);
            if (parts.length != 4 || !parts[0].equals("v1") || !keys.containsKey(parts[1])) throw new IllegalArgumentException();
            byte[] nonce = Base64.getUrlDecoder().decode(parts[2]);
            if (nonce.length != 12) throw new IllegalArgumentException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keys.get(parts[1]), "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad(usuarioId, field, parts[1]));
            return new String(cipher.doFinal(Base64.getUrlDecoder().decode(parts[3])), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) { throw new DadosProtegidosException(); }
    }

    private byte[] aad(long id, String field, String version) {
        return ("agenda-sa:v1:" + version + ":" + id + ":" + field).getBytes(StandardCharsets.UTF_8);
    }

    public String cpfIndex(String normalizedCpf) {
        if (!normalizedCpf.matches("[0-9]{11}")) throw new IllegalArgumentException("CPF deve estar normalizado.");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(normalizedCpf.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException ex) { throw new DadosProtegidosException(); }
    }
}
