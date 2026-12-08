package io.github.barakes.clinicdesk;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The answers the API gives when it says no. Each has its HTTP status. */
public final class Errors {

    private Errors() {
    }

    /** Something in the request that the server won't keep. */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class BadRequest extends RuntimeException {
        public BadRequest(String message) {
            super(message);
        }
    }

    /** Not signed in, or the sign-in is no longer valid. */
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public static class Unauthorized extends RuntimeException {
        public Unauthorized() {
            super("Sign in first");
        }
    }

    /**
     * Not there, or not this therapist's: both answered the same, so one therapist can't learn
     * which patients exist under another.
     */
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class NotFound extends RuntimeException {
        public NotFound() {
            super("Not found");
        }
    }

    /** Already there (an email that already has an account). */
    @ResponseStatus(HttpStatus.CONFLICT)
    public static class Conflict extends RuntimeException {
        public Conflict(String message) {
            super(message);
        }
    }
}
