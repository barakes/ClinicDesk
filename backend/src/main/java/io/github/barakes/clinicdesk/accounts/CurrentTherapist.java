package io.github.barakes.clinicdesk.accounts;

import org.springframework.stereotype.Component;

import io.github.barakes.clinicdesk.Errors;

/** Reads "Authorization: Bearer <token>" and finds whose it is. */
@Component
public class CurrentTherapist {

    private static final String PREFIX = "Bearer ";

    private final AccountService accounts;

    public CurrentTherapist(AccountService accounts) {
        this.accounts = accounts;
    }

    public Therapist of(String authorization) {
        return accounts.therapistOf(tokenOf(authorization));
    }

    static String tokenOf(String authorization) {
        if (authorization == null || !authorization.startsWith(PREFIX)) {
            throw new Errors.Unauthorized();
        }
        return authorization.substring(PREFIX.length()).trim();
    }
}
