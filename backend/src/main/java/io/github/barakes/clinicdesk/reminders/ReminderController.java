package io.github.barakes.clinicdesk.reminders;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.barakes.clinicdesk.accounts.CurrentTherapist;
import io.github.barakes.clinicdesk.appointments.AppointmentService;
import io.github.barakes.clinicdesk.limits.AttemptLimiter;
import io.github.barakes.clinicdesk.limits.ClientAddress;
import io.github.barakes.clinicdesk.limits.TooManyAttemptsException;

/**
 * GET    /api/reminders?day=2026-12-09        -> {text, sessions: [{id, patientName, phone, startsAt, endsAt, remindedAt}]}
 * PUT    /api/reminders/text  {text}          -> 204 (blank: back to the default)
 * POST   /api/appointments/{id}/reminded      -> {remindedAt}
 * DELETE /api/appointments/{id}/reminded      -> 204 (it wasn't sent after all)
 */
@RestController
public class ReminderController {

    public record Text(String text) {
    }

    private final ReminderService reminders;
    private final AppointmentService appointments;
    private final CurrentTherapist current;
    private final AttemptLimiter writeLimiter;
    private final ClientAddress clientAddress;

    public ReminderController(ReminderService reminders, AppointmentService appointments, CurrentTherapist current,
                              AttemptLimiter writeLimiter, ClientAddress clientAddress) {
        this.reminders = reminders;
        this.appointments = appointments;
        this.current = current;
        this.writeLimiter = writeLimiter;
        this.clientAddress = clientAddress;
    }

    @GetMapping("/api/reminders")
    public ReminderService.Day day(@RequestHeader(value = "Authorization", required = false) String authorization,
                                   @RequestParam LocalDate day) {
        return reminders.of(current.of(authorization).getId(), day);
    }

    @PutMapping("/api/reminders/text")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void text(@RequestHeader(value = "Authorization", required = false) String authorization,
                     @RequestBody Text body, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        reminders.setText(therapist, body.text());
    }

    @PostMapping("/api/appointments/{id}/reminded")
    public Map<String, Instant> reminded(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @PathVariable Long id, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        Map<String, Instant> answer = new HashMap<>();
        answer.put("remindedAt", appointments.markReminded(therapist, id, true));
        return answer;
    }

    @DeleteMapping("/api/appointments/{id}/reminded")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void notReminded(@RequestHeader(value = "Authorization", required = false) String authorization,
                            @PathVariable Long id, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        appointments.markReminded(therapist, id, false);
    }

    private void limit(HttpServletRequest request) {
        String address = clientAddress.of(request);
        if (writeLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        writeLimiter.record(address);
    }
}
