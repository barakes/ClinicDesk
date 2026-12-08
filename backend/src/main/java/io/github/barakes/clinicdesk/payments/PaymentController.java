package io.github.barakes.clinicdesk.payments;

import java.time.YearMonth;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.barakes.clinicdesk.accounts.CurrentTherapist;
import io.github.barakes.clinicdesk.limits.AttemptLimiter;
import io.github.barakes.clinicdesk.limits.ClientAddress;
import io.github.barakes.clinicdesk.limits.TooManyAttemptsException;

/**
 * GET    /api/payments?month=2026-12               -> {owing: [per patient], owedTotal, month: {month, total, sessions}}
 * POST   /api/appointments/{id}/payment {method, price} -> 204   (price: none for the session's own)
 * DELETE /api/appointments/{id}/payment            -> 204   (marked by mistake)
 * POST   /api/patients/{id}/payment  {method}      -> {paid: n}   everything that patient owes
 * method: bit, cash, transfer or other.
 */
@RestController
public class PaymentController {

    public record Payment(String method, Integer price) {
    }

    private final PaymentService payments;
    private final CurrentTherapist current;
    private final AttemptLimiter writeLimiter;
    private final ClientAddress clientAddress;

    public PaymentController(PaymentService payments, CurrentTherapist current, AttemptLimiter writeLimiter,
                             ClientAddress clientAddress) {
        this.payments = payments;
        this.current = current;
        this.writeLimiter = writeLimiter;
        this.clientAddress = clientAddress;
    }

    @GetMapping("/api/payments")
    public PaymentService.Overview overview(@RequestHeader(value = "Authorization", required = false) String authorization,
                                           @RequestParam YearMonth month) {
        return payments.overview(current.of(authorization).getId(), month);
    }

    @PostMapping("/api/appointments/{id}/payment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pay(@RequestHeader(value = "Authorization", required = false) String authorization,
                    @PathVariable Long id, @RequestBody Payment body, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        payments.pay(therapist, id, body.method(), body.price());
    }

    @DeleteMapping("/api/appointments/{id}/payment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unpay(@RequestHeader(value = "Authorization", required = false) String authorization,
                      @PathVariable Long id, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        payments.unpay(therapist, id);
    }

    @PostMapping("/api/patients/{id}/payment")
    public Map<String, Integer> payAll(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @PathVariable Long id, @RequestBody Payment body, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        return Map.of("paid", payments.payAll(therapist, id, body.method()));
    }

    private void limit(HttpServletRequest request) {
        String address = clientAddress.of(request);
        if (writeLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        writeLimiter.record(address);
    }
}
