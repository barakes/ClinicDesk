package io.github.barakes.clinicdesk.answers;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The link in a reminder that lets the patient answer, without signing in: "/c/{id}.{signature}".
 * The signature is an HMAC-SHA256 of the session's number with a secret only the server knows (cut to 128 bits),
 * so a link can't be guessed or changed into another session's, and nothing has to be stored for it.
 */
@Component
public class AnswerLinks {

    private static final Logger log = LoggerFactory.getLogger(AnswerLinks.class);
    private static final int SIGNATURE_BYTES = 16;
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final byte[] secret;

    public AnswerLinks(@Value("${links.secret:}") String secret) {
        if (secret.length() >= 32) {
            this.secret = secret.getBytes(StandardCharsets.UTF_8);
        } else {
            // Fine on your computer; on Render, LINK_SECRET must be set, or links sent before a restart stop working.
            log.warn("LINK_SECRET is missing or shorter than 32 characters: links will last only until the server restarts");
            this.secret = new byte[32];
            new SecureRandom().nextBytes(this.secret);
        }
    }

    public String tokenFor(Long appointmentId) {
        return appointmentId + "." + ENCODER.encodeToString(sign(appointmentId));
    }

    /** The session a token is for, or null if it isn't a real one. Compared in constant time. */
    public Long appointmentOf(String token) {
        if (token == null || token.length() > 64) {
            return null;
        }
        int dot = token.indexOf('.');
        if (dot < 1) {
            return null;
        }
        Long id;
        byte[] given;
        try {
            id = Long.parseLong(token.substring(0, dot));
            given = Base64.getUrlDecoder().decode(token.substring(dot + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
        return id > 0 && MessageDigest.isEqual(given, sign(id)) ? id : null;
    }

    private byte[] sign(Long appointmentId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] full = mac.doFinal(("appointment:" + appointmentId).getBytes(StandardCharsets.UTF_8));
            return Arrays.copyOf(full, SIGNATURE_BYTES);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Every Java has HmacSHA256", e);
        }
    }
}
