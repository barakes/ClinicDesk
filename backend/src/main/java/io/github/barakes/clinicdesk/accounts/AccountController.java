package io.github.barakes.clinicdesk.accounts;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.barakes.clinicdesk.Errors;
import io.github.barakes.clinicdesk.limits.AttemptLimiter;
import io.github.barakes.clinicdesk.limits.ClientAddress;
import io.github.barakes.clinicdesk.limits.TooManyAttemptsException;

/**
 * POST   /api/therapists   {email, password} -> 201 {token}   sign up (and signed in)
 * POST   /api/sessions  {email, password} -> 200 {token}   sign in; 401 when wrong
 * DELETE /api/sessions                    -> 204           sign out
 * GET    /api/me                          -> {email}
 * DELETE /api/me                          -> 204           the account and everything under it
 */
@RestController
public class AccountController {

    public record Credentials(String email, String password) {
    }

    private final AccountService accounts;
    private final CurrentTherapist current;
    private final AttemptLimiter signInLimiter;
    private final AttemptLimiter signUpLimiter;
    private final ClientAddress clientAddress;

    public AccountController(AccountService accounts, CurrentTherapist current, AttemptLimiter signInLimiter,
                             AttemptLimiter signUpLimiter, ClientAddress clientAddress) {
        this.accounts = accounts;
        this.current = current;
        this.signInLimiter = signInLimiter;
        this.signUpLimiter = signUpLimiter;
        this.clientAddress = clientAddress;
    }

    @PostMapping("/api/therapists")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> signUp(@RequestBody Credentials body, HttpServletRequest request) {
        String address = clientAddress.of(request);
        if (signUpLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        signUpLimiter.record(address);
        return Map.of("token", accounts.signUp(body.email(), body.password()));
    }

    @PostMapping("/api/sessions")
    public Map<String, String> signIn(@RequestBody Credentials body, HttpServletRequest request) {
        String address = clientAddress.of(request);
        if (signInLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        String token = accounts.signIn(body.email(), body.password());
        if (token == null) {
            signInLimiter.record(address);
            throw new Errors.Unauthorized();
        }
        return Map.of("token", token);
    }

    @DeleteMapping("/api/sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void signOut(@RequestHeader(value = "Authorization", required = false) String authorization) {
        accounts.signOut(CurrentTherapist.tokenOf(authorization));
    }

    @GetMapping("/api/me")
    public Map<String, String> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return Map.of("email", current.of(authorization).getEmail());
    }

    @DeleteMapping("/api/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@RequestHeader(value = "Authorization", required = false) String authorization) {
        accounts.deleteAccount(current.of(authorization));
    }
}
