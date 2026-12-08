package io.github.barakes.clinicdesk.answers;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.barakes.clinicdesk.Errors;
import io.github.barakes.clinicdesk.appointments.Appointment;
import io.github.barakes.clinicdesk.appointments.AppointmentRepository;

/**
 * What the patient sees and does through the link: only the session's time, and two answers.
 * No name, no phone, nothing about the therapy. An answer can change until the session starts;
 * "can't come" tells the therapist, who decides what happens to the session (it isn't cancelled by itself).
 */
@Service
public class AnswerService {

    public static final String COMING = "coming";
    public static final String CANCEL = "cancel";

    /** status: "booked" or "cancelled" (by the therapist); open: an answer can still be given. */
    public record Seen(Instant startsAt, Instant endsAt, String status, String response, boolean open) {
    }

    /** Past the session: the link has done its job. */
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.GONE)
    public static class Over extends RuntimeException {
        public Over() {
            super("This session is over");
        }
    }

    private final AppointmentRepository appointments;
    private final AnswerLinks links;
    private final Clock clock;

    public AnswerService(AppointmentRepository appointments, AnswerLinks links, Clock clock) {
        this.appointments = appointments;
        this.links = links;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Seen see(String token) {
        Appointment a = find(token);
        return new Seen(a.getStartsAt(), a.getEndsAt(), a.getStatus(), a.getResponse(), isOpen(a));
    }

    @Transactional
    public void answer(String token, String response) {
        if (!COMING.equals(response) && !CANCEL.equals(response)) {
            throw new Errors.BadRequest("The answer is coming or cancel");
        }
        Appointment a = find(token);
        if (!isOpen(a)) {
            throw new Over();
        }
        a.answer(response, clock.instant());
    }

    private boolean isOpen(Appointment a) {
        return Appointment.BOOKED.equals(a.getStatus()) && clock.instant().isBefore(a.getStartsAt());
    }

    private Appointment find(String token) {
        Long id = links.appointmentOf(token);
        if (id == null) {
            throw new Errors.NotFound();
        }
        Appointment a = appointments.findById(id).orElseThrow(Errors.NotFound::new);
        if (clock.instant().isAfter(a.getEndsAt().plusSeconds(24 * 3600))) {
            throw new Over(); // a day after the session, the link shows nothing at all
        }
        return a;
    }
}
