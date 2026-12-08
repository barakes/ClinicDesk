package io.github.barakes.clinicdesk.accounts;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.barakes.clinicdesk.Errors;

/**
 * Signing up, signing in and out, and finding the therapist behind a token.
 *
 * A sign-in is a random token (32 bytes, from SecureRandom) that the browser keeps and sends with every request.
 * The server keeps only its SHA-256, so a copy of the database is no way in. Tokens last 90 days.
 */
@Service
public class AccountService {

    static final Duration TOKEN_LIFE = Duration.ofDays(90);
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]{1,64}@[^\\s@]{1,190}\\.[^\\s@]{2,}");
    private static final int MIN_PASSWORD = 8;
    /** BCrypt reads only the first 72 bytes; a longer password would only seem to count in full. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final TherapistRepository therapists;
    private final AuthTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    /** Checked against when the email has no account, so both kinds of failure take the same time. */
    private final String unusedHash;

    public AccountService(TherapistRepository therapists, AuthTokenRepository tokens, PasswordEncoder encoder, Clock clock) {
        this.therapists = therapists;
        this.tokens = tokens;
        this.encoder = encoder;
        this.clock = clock;
        this.unusedHash = encoder.encode("not-a-password-anyone-has");
    }

    /** A new account, signed in. 409 if the email already has one. */
    @Transactional
    public String signUp(String email, String password) {
        String normalized = normalize(email);
        checkPassword(password);
        if (therapists.existsByEmail(normalized)) {
            throw new Errors.Conflict("This email already has an account");
        }
        Therapist therapist;
        try {
            therapist = therapists.saveAndFlush(new Therapist(normalized, encoder.encode(password), clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same email at the same moment: the database's unique email decides.
            throw new Errors.Conflict("This email already has an account");
        }
        return newToken(therapist.getId());
    }

    /**
     * Signs in, or null when the email or the password is wrong. The same null either way:
     * the answer doesn't tell which emails have an account.
     */
    @Transactional
    public String signIn(String email, String password) {
        var therapist = therapists.findByEmail(email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
        String hash = therapist.map(Therapist::getPasswordHash).orElse(unusedHash);
        boolean matches = password != null && encoder.matches(password, hash);
        return therapist.isPresent() && matches ? newToken(therapist.get().getId()) : null;
    }

    @Transactional
    public void signOut(String token) {
        tokens.deleteById(hash(token));
    }

    /** The therapist behind a token; 401 when there's none, or it's expired. */
    @Transactional(readOnly = true)
    public Therapist therapistOf(String token) {
        if (token == null || token.isBlank()) {
            throw new Errors.Unauthorized();
        }
        AuthToken found = tokens.findById(hash(token)).orElseThrow(Errors.Unauthorized::new);
        if (found.getExpiresAt().isBefore(clock.instant())) {
            throw new Errors.Unauthorized();
        }
        return therapists.findById(found.getTherapistId()).orElseThrow(Errors.Unauthorized::new);
    }

    /** Deletes the account and, through the database, everything under it: patients, appointments, sign-ins. */
    @Transactional
    public void deleteAccount(Therapist therapist) {
        therapists.deleteById(therapist.getId());
    }

    @Scheduled(fixedRate = 24 * 60 * 60 * 1000)
    public void forgetExpiredTokens() {
        tokens.deleteExpired(clock.instant());
    }

    private String newToken(Long therapistId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new AuthToken(hash(token), therapistId, clock.instant().plus(TOKEN_LIFE)));
        return token;
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java has SHA-256", e);
        }
    }

    private static String normalize(String email) {
        String trimmed = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (trimmed.length() > 254 || !EMAIL.matcher(trimmed).matches()) {
            throw new Errors.BadRequest("That doesn't look like an email address");
        }
        return trimmed;
    }

    private static void checkPassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new Errors.BadRequest("A password is at least 8 characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new Errors.BadRequest("A password is at most 72 bytes (about 72 English or 36 Hebrew characters)");
        }
    }
}
