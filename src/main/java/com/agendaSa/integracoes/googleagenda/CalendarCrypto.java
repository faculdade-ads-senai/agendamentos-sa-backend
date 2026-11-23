package com.agendaSa.integracoes.googleagenda;

import com.agendaSa.shared.crypto.EncryptionKeyring;

import org.springframework.stereotype.Component;

@Component
public class CalendarCrypto {
    private final EncryptionKeyring keys;

    public CalendarCrypto(
            GoogleAgendaConfig.Properties p, org.springframework.core.env.Environment env) {
        keys =
                p.enabled()
                        ? new EncryptionKeyring(p.encryptionKey(), p.keyVersion(), p.previousKeys())
                        : null;
        if (p.enabled()) {
            if (p.clientId()
                    .equals(
                            env.getProperty(
                                    "spring.security.oauth2.client.registration.google.client-id")))
                throw new IllegalStateException("Utilize um cliente OAuth exclusivo do calendario");
            var calendar = java.util.Base64.getDecoder().decode(p.encryptionKey());
            for (var configured :
                    new String[] {
                        env.getProperty("app.data.encryption-key", ""),
                        env.getProperty("app.data.hmac-key", "")
                    })
                if (!configured.isBlank()
                        && java.security.MessageDigest.isEqual(
                                calendar, java.util.Base64.getDecoder().decode(configured)))
                    throw new IllegalStateException(
                            "A chave do calendario deve ser independente das chaves cadastrais");
        }
    }

    public String encrypt(long user, String value) {
        exigir();
        return keys.encrypt("agenda-sa:google-agenda:refresh:" + user, value);
    }

    public String decrypt(long user, String value) {
        exigir();
        return keys.decrypt("agenda-sa:google-agenda:refresh:" + user, value);
    }

    private void exigir() {
        if (keys == null) throw new GoogleFalha("integracao_desabilitada", true);
    }
}
