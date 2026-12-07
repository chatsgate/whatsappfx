package chatsgate.whatsappfx.core.google;

import chatsgate.whatsappfx.core.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Small secrets (a Google refresh token) sealed with AES-GCM under a key derived from the app's session key, which is itself held by
 * the operating system's own protection ({@link KeyStore}: DPAPI on Windows, the login Keychain on a Mac). A copy of the data folder
 * is therefore unreadable elsewhere, as the session store is. The sealed text is "v1.&lt;base64 iv&gt;.&lt;base64 ciphertext&gt;".
 */
public final class Secrets {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Secrets() { }

    public static String seal(String plain) {
        return seal(plain, KeyStore.key());
    }

    public static String open(String sealed) {
        return open(sealed, KeyStore.key());
    }

    public static String seal(String plain, byte[] sessionKey) {
        try {
            var iv = new byte[12];
            RANDOM.nextBytes(iv);
            var c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key(sessionKey), new GCMParameterSpec(128, iv));
            var enc = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            var b64 = Base64.getEncoder();
            return "v1." + b64.encodeToString(iv) + "." + b64.encodeToString(enc);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("could not seal a secret", e);
        }
    }

    public static String open(String sealed, byte[] sessionKey) {
        try {
            var p = sealed.split("\\.");
            if (p.length != 3 || !p[0].equals("v1")) throw new IllegalStateException("not a sealed secret");
            var b64 = Base64.getDecoder();
            var c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(sessionKey), new GCMParameterSpec(128, b64.decode(p[1])));
            return new String(c.doFinal(b64.decode(p[2])), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("could not open a sealed secret (the session key changed?)", e);
        }
    }

    private static SecretKeySpec key(byte[] sessionKey) throws GeneralSecurityException {
        var md = MessageDigest.getInstance("SHA-256");
        md.update("whatsappfx.google.tokens".getBytes(StandardCharsets.UTF_8));
        md.update(sessionKey);
        return new SecretKeySpec(md.digest(), "AES");
    }
}
