package io.github.barakes.clinicdesk.accounts;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A sign-in: the SHA-256 of the token the browser holds, whose it is, and until when it's good. */
@Entity
@Table(name = "auth_tokens")
public class AuthToken {

    @Id
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Column(name = "therapist_id", nullable = false)
    private Long therapistId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected AuthToken() {
    }

    public AuthToken(String tokenHash, Long therapistId, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.therapistId = therapistId;
        this.expiresAt = expiresAt;
    }

    public Long getTherapistId() {
        return therapistId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
