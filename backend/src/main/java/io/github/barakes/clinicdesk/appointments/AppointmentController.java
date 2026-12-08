package io.github.barakes.clinicdesk.appointments;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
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
import io.github.barakes.clinicdesk.limits.AttemptLimiter;
import io.github.barakes.clinicdesk.limits.ClientAddress;
import io.github.barakes.clinicdesk.limits.TooManyAttemptsException;

/**
 * GET    /api/appointments?from=&to=           -> booked sessions starting in [from, to), by time
 * POST   /api/appointments  {patientId, startsAt, minutes, weeks} -> 201 the sessions made (weeks > 1: every week)
 * PUT    /api/appointments/{id}  {startsAt, minutes} -> the session, moved
 * DELETE /api/appointments/{id}?andFollowing=  -> {cancelled: n}
 * A time that's taken: 409 {taken: [the asked times that are taken]}.
 */
@RestController
public class AppointmentController {

    public record NewAppointment(Long patientId, Instant startsAt, Integer minutes, Integer weeks) {
    }

    public record Move(Instant startsAt, Integer minutes) {
    }

    private final AppointmentService appointments;
    private final CurrentTherapist current;
    private final AttemptLimiter writeLimiter;
    private final ClientAddress clientAddress;

    public AppointmentController(AppointmentService appointments, CurrentTherapist current,
                                 AttemptLimiter writeLimiter, ClientAddress clientAddress) {
        this.appointments = appointments;
        this.current = current;
        this.writeLimiter = writeLimiter;
        this.clientAddress = clientAddress;
    }

    @GetMapping("/api/appointments")
    public List<AppointmentService.AppointmentView> between(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam Instant from, @RequestParam Instant to) {
        return appointments.between(current.of(authorization).getId(), from, to);
    }

    @PostMapping("/api/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    public List<AppointmentService.AppointmentView> book(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody NewAppointment body, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        return appointments.book(therapist, body.patientId(), body.startsAt(), body.minutes(), body.weeks());
    }

    @PutMapping("/api/appointments/{id}")
    public AppointmentService.AppointmentView move(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id, @RequestBody Move body, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        return appointments.move(therapist, id, body.startsAt(), body.minutes());
    }

    @DeleteMapping("/api/appointments/{id}")
    public Map<String, Integer> cancel(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id, @RequestParam(defaultValue = "false") boolean andFollowing,
            HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        return Map.of("cancelled", appointments.cancel(therapist, id, andFollowing));
    }

    /** Which times are taken, so the page can say exactly which week clashes. */
    @ExceptionHandler(AppointmentService.Taken.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, List<Instant>> taken(AppointmentService.Taken e) {
        return Map.of("taken", e.getTimes());
    }

    private void limit(HttpServletRequest request) {
        String address = clientAddress.of(request);
        if (writeLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        writeLimiter.record(address);
    }
}
