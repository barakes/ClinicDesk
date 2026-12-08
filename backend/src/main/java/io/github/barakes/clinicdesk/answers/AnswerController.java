package io.github.barakes.clinicdesk.answers;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.barakes.clinicdesk.Errors;
import io.github.barakes.clinicdesk.limits.AttemptLimiter;
import io.github.barakes.clinicdesk.limits.ClientAddress;
import io.github.barakes.clinicdesk.limits.TooManyAttemptsException;

/**
 * For the patient, without signing in (the link is the key):
 * GET  /api/answers/{token}             -> {startsAt, endsAt, status, response, open}
 * POST /api/answers/{token}  {response} -> 204   ("coming" or "cancel")
 * A wrong link is a 404; too many wrong links from one address, a 429 (no guessing).
 */
@RestController
public class AnswerController {

    public record Answer(String response) {
    }

    private final AnswerService answers;
    private final AttemptLimiter linkFailureLimiter;
    private final ClientAddress clientAddress;

    public AnswerController(AnswerService answers, AttemptLimiter linkFailureLimiter, ClientAddress clientAddress) {
        this.answers = answers;
        this.linkFailureLimiter = linkFailureLimiter;
        this.clientAddress = clientAddress;
    }

    @GetMapping("/api/answers/{token}")
    public AnswerService.Seen see(@PathVariable String token, HttpServletRequest request) {
        return guarded(request, () -> answers.see(token));
    }

    @PostMapping("/api/answers/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void answer(@PathVariable String token, @RequestBody Answer body, HttpServletRequest request) {
        guarded(request, () -> {
            answers.answer(token, body.response());
            return null;
        });
    }

    private <T> T guarded(HttpServletRequest request, java.util.function.Supplier<T> call) {
        String address = clientAddress.of(request);
        if (linkFailureLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        try {
            return call.get();
        } catch (Errors.NotFound e) {
            linkFailureLimiter.record(address);
            throw e;
        }
    }
}
