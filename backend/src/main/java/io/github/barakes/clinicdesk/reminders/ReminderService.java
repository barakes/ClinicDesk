package io.github.barakes.clinicdesk.reminders;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.barakes.clinicdesk.Errors;
import io.github.barakes.clinicdesk.appointments.Appointment;
import io.github.barakes.clinicdesk.appointments.AppointmentRepository;
import io.github.barakes.clinicdesk.appointments.AppointmentService;
import io.github.barakes.clinicdesk.patients.Patient;
import io.github.barakes.clinicdesk.patients.PatientRepository;

/**
 * The day's reminders: every booked session with the patient's phone, and whether its reminder went out.
 * The message itself is sent by the therapist, from her own WhatsApp (a wa.me link the page opens):
 * no WhatsApp business account, nothing paid, and the patient sees her number as always.
 */
@Service
public class ReminderService {

    /** Placeholders the page fills: {שם} the first name, {יום} the day, {תאריך} the date, {שעה} the hour. */
    public static final String DEFAULT_TEXT = "היי {שם}, תזכורת לפגישה שלנו {יום}, {תאריך} בשעה {שעה}. נתראה!";
    static final int MAX_TEXT = 500;

    public record Session(Long id, String patientName, String phone, Instant startsAt, Instant endsAt,
                          Instant remindedAt) {
    }

    public record Day(String text, List<Session> sessions) {
    }

    private final AppointmentRepository appointments;
    private final PatientRepository patients;
    private final JdbcClient jdbc;

    public ReminderService(AppointmentRepository appointments, PatientRepository patients, DataSource dataSource) {
        this.appointments = appointments;
        this.patients = patients;
        this.jdbc = JdbcClient.create(dataSource);
    }

    @Transactional(readOnly = true)
    public Day of(Long therapistId, LocalDate day) {
        if (day == null) {
            throw new Errors.BadRequest("Which day?");
        }
        Instant from = day.atStartOfDay(AppointmentService.ISRAEL).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(AppointmentService.ISRAEL).toInstant();
        List<Appointment> list = appointments.findBooked(therapistId, from, to);
        Map<Long, Patient> byId = patients.findAllById(list.stream().map(Appointment::getPatientId).distinct().toList())
                .stream().filter(p -> p.getTherapistId().equals(therapistId))
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        List<Session> sessions = list.stream()
                .filter(a -> byId.containsKey(a.getPatientId()))
                .map(a -> {
                    Patient p = byId.get(a.getPatientId());
                    return new Session(a.getId(), p.getName(), p.getPhone(), a.getStartsAt(), a.getEndsAt(), a.getRemindedAt());
                })
                .toList();
        return new Day(text(therapistId), sessions);
    }

    /** The therapist's wording; blank (or null) goes back to the default one. */
    public void setText(Long therapistId, String text) {
        String trimmed = text == null ? "" : text.strip();
        if (trimmed.length() > MAX_TEXT) {
            throw new Errors.BadRequest("A reminder is at most " + MAX_TEXT + " characters");
        }
        jdbc.sql("UPDATE therapists SET reminder_text = :text WHERE id = :id")
                .param("text", trimmed.isEmpty() ? null : trimmed)
                .param("id", therapistId)
                .update();
    }

    private String text(Long therapistId) {
        return jdbc.sql("SELECT reminder_text FROM therapists WHERE id = :id")
                .param("id", therapistId)
                .query((rs, row) -> rs.getString(1))
                .optional()
                .filter(t -> t != null && !t.isBlank())
                .orElse(DEFAULT_TEXT);
    }
}
