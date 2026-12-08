package io.github.barakes.clinicdesk.appointments;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.barakes.clinicdesk.Errors;
import io.github.barakes.clinicdesk.patients.Patient;
import io.github.barakes.clinicdesk.patients.PatientRepository;
import io.github.barakes.clinicdesk.patients.PatientService;

/**
 * The calendar. A therapist's booked sessions never overlap: checked here first, for a clear answer, and
 * by the database itself (an exclusion constraint), so two requests at the same moment can't both get in.
 */
@Service
public class AppointmentService {

    static final int MIN_MINUTES = 10;
    static final int MAX_MINUTES = 240;
    static final int MAX_WEEKS = 52;
    /** At most this much calendar in one request. */
    static final Duration MAX_RANGE = Duration.ofDays(62);
    /** Weekly sessions repeat on the same clock time in Israel, also across the change to and from summer time. */
    public static final ZoneId ISRAEL = ZoneId.of("Asia/Jerusalem");

    /**
     * response: the patient's answer through the reminder's link ("coming", "cancel"), or null.
     * price: this session's, or the patient's usual one (null if neither is set). paidMethod: null until paid.
     */
    public record AppointmentView(Long id, Long patientId, String patientName, Instant startsAt, Instant endsAt,
                                  boolean weekly, String response, Integer price, String paidMethod) {
    }

    /** The answer when a time is taken: which of the asked times are. */
    public static class Taken extends Errors.Conflict {
        private final List<Instant> times;

        Taken(List<Instant> times) {
            super("That time is taken");
            this.times = times;
        }

        public List<Instant> getTimes() {
            return times;
        }
    }

    private final AppointmentRepository appointments;
    private final PatientService patients;
    private final PatientRepository patientRows;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, PatientService patients,
                              PatientRepository patientRows, Clock clock) {
        this.appointments = appointments;
        this.patients = patients;
        this.patientRows = patientRows;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AppointmentView> between(Long therapistId, Instant from, Instant to) {
        if (from == null || to == null || !to.isAfter(from) || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new Errors.BadRequest("Ask for up to 62 days at a time");
        }
        return views(therapistId, appointments.findBooked(therapistId, from, to));
    }

    /**
     * Books a session, or the same one every week for `weeks` weeks. All or nothing: if any of the weeks is
     * taken, none is booked, and the answer says which.
     */
    @Transactional
    public List<AppointmentView> book(Long therapistId, Long patientId, Instant startsAt, Integer minutes, Integer weeks) {
        Patient patient = patients.get(therapistId, patientId);
        Duration length = length(minutes);
        int count = weeks == null ? 1 : weeks;
        if (count < 1 || count > MAX_WEEKS) {
            throw new Errors.BadRequest("Every week is for 1 to " + MAX_WEEKS + " weeks");
        }
        checkStart(startsAt);
        ZonedDateTime first = startsAt.atZone(ISRAEL);
        UUID series = count > 1 ? UUID.randomUUID() : null;
        List<Appointment> made = new ArrayList<>();
        List<Instant> taken = new ArrayList<>();
        for (int week = 0; week < count; week++) {
            Instant start = first.plusWeeks(week).toInstant();
            Instant end = start.plus(length);
            if (appointments.overlaps(therapistId, start, end, -1L)) {
                taken.add(start);
            }
            made.add(new Appointment(therapistId, patient.getId(), start, end, series, clock.instant()));
        }
        if (!taken.isEmpty()) {
            throw new Taken(taken);
        }
        return views(therapistId, saveAll(made));
    }

    /** Moves one session (only this one, even if it's weekly). */
    @Transactional
    public AppointmentView move(Long therapistId, Long id, Instant startsAt, Integer minutes) {
        Appointment appointment = booked(therapistId, id);
        checkStart(startsAt);
        Instant end = startsAt.plus(length(minutes));
        if (appointments.overlaps(therapistId, startsAt, end, appointment.getId())) {
            throw new Taken(List.of(startsAt));
        }
        appointment.moveTo(startsAt, end);
        return views(therapistId, saveAll(List.of(appointment))).getFirst();
    }

    /** Cancels a session; with `andFollowing`, also the weeks after it in the same weekly session. */
    @Transactional
    public int cancel(Long therapistId, Long id, boolean andFollowing) {
        Appointment appointment = booked(therapistId, id);
        List<Appointment> toCancel = andFollowing && appointment.getSeriesId() != null
                ? appointments.findSeriesFrom(therapistId, appointment.getSeriesId(), appointment.getStartsAt())
                : List.of(appointment);
        toCancel.forEach(Appointment::cancel);
        return toCancel.size();
    }

    /** Marks that the reminder was sent (or, with null, that it wasn't after all). */
    @Transactional
    public Instant markReminded(Long therapistId, Long id, boolean sent) {
        Appointment appointment = booked(therapistId, id);
        appointment.markReminded(sent ? clock.instant() : null);
        return appointment.getRemindedAt();
    }

    /** The therapist's own session, still booked; 404 otherwise. */
    public Appointment booked(Long therapistId, Long id) {
        Appointment appointment = appointments.findByIdAndTherapistId(id, therapistId).orElseThrow(Errors.NotFound::new);
        if (!Appointment.BOOKED.equals(appointment.getStatus())) {
            throw new Errors.NotFound();
        }
        return appointment;
    }

    private List<Appointment> saveAll(List<Appointment> list) {
        try {
            return appointments.saveAllAndFlush(list);
        } catch (DataIntegrityViolationException e) {
            // Another request booked the same time a moment ago: the database's constraint caught it.
            throw new Taken(list.stream().map(Appointment::getStartsAt).toList());
        }
    }

    /** This session's own price, or else its patient's usual one. */
    public static Integer priceOf(Appointment a, Patient p) {
        return a.getPrice() != null ? a.getPrice() : p == null ? null : p.getSessionPrice();
    }

    private static Duration length(Integer minutes) {
        if (minutes == null || minutes < MIN_MINUTES || minutes > MAX_MINUTES || minutes % 5 != 0) {
            throw new Errors.BadRequest("A session is " + MIN_MINUTES + " to " + MAX_MINUTES + " minutes, in 5s");
        }
        return Duration.ofMinutes(minutes);
    }

    private static void checkStart(Instant startsAt) {
        if (startsAt == null) {
            throw new Errors.BadRequest("When does it start?");
        }
        ZonedDateTime local = startsAt.atZone(ISRAEL);
        if (local.getMinute() % 5 != 0 || local.getSecond() != 0 || local.getNano() != 0) {
            throw new Errors.BadRequest("Sessions start on a 5-minute mark");
        }
    }

    private List<AppointmentView> views(Long therapistId, List<Appointment> list) {
        Map<Long, Patient> byId = patientRows.findAllById(list.stream().map(Appointment::getPatientId).distinct().toList())
                .stream().filter(p -> p.getTherapistId().equals(therapistId))
                .collect(Collectors.toMap(Patient::getId, p -> p, (a, b) -> a));
        return list.stream()
                .map(a -> {
                    Patient p = byId.get(a.getPatientId());
                    return new AppointmentView(a.getId(), a.getPatientId(), p == null ? "" : p.getName(),
                            a.getStartsAt(), a.getEndsAt(), a.getSeriesId() != null, a.getResponse(),
                            priceOf(a, p), a.getPaidMethod());
                })
                .toList();
    }
}
