package io.github.barakes.clinicdesk.payments;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.barakes.clinicdesk.Errors;
import io.github.barakes.clinicdesk.appointments.Appointment;
import io.github.barakes.clinicdesk.appointments.AppointmentRepository;
import io.github.barakes.clinicdesk.appointments.AppointmentService;
import io.github.barakes.clinicdesk.patients.Patient;
import io.github.barakes.clinicdesk.patients.PatientRepository;
import io.github.barakes.clinicdesk.patients.PatientService;

/**
 * Who paid, and who still owes. A session is owed once it's over and booked (not cancelled) and not marked paid.
 * Its price is its own, or its patient's usual one; when it's paid, the price paid is kept on the session.
 */
@Service
public class PaymentService {

    static final Set<String> METHODS = Set.of("bit", "cash", "transfer", "other");
    static final int MAX_PRICE = 10_000;

    /** One session not paid yet. price: null when neither the session nor the patient has one. */
    public record OwedSession(Long id, Instant startsAt, Integer price) {
    }

    /** total: the sum of the known prices; unpriced: how many sessions have no price yet. */
    public record Owing(Long patientId, String name, String phone, List<OwedSession> sessions, int total, int unpriced) {
    }

    public record PaidSession(Long id, String patientName, Instant startsAt, Integer price, String method, Instant paidAt) {
    }

    /** month: "2026-12"; total: what came in that month, by when it was paid. */
    public record Month(String month, int total, List<PaidSession> sessions) {
    }

    public record Overview(List<Owing> owing, int owedTotal, Month month) {
    }

    private final AppointmentRepository appointments;
    private final AppointmentService calendar;
    private final PatientRepository patientRows;
    private final PatientService patients;
    private final Clock clock;

    public PaymentService(AppointmentRepository appointments, AppointmentService calendar,
                          PatientRepository patientRows, PatientService patients, Clock clock) {
        this.appointments = appointments;
        this.calendar = calendar;
        this.patientRows = patientRows;
        this.patients = patients;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Overview overview(Long therapistId, YearMonth month) {
        if (month == null) {
            throw new Errors.BadRequest("Which month?");
        }
        List<Appointment> unpaid = appointments.findUnpaid(therapistId, clock.instant());
        Instant from = month.atDay(1).atStartOfDay(AppointmentService.ISRAEL).toInstant();
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay(AppointmentService.ISRAEL).toInstant();
        List<Appointment> paid = appointments.findPaid(therapistId, from, to);
        Map<Long, Patient> byId = patientsOf(therapistId, unpaid, paid);

        Map<Long, List<Appointment>> perPatient = new LinkedHashMap<>();
        for (Appointment a : unpaid) {
            if (byId.containsKey(a.getPatientId())) {
                perPatient.computeIfAbsent(a.getPatientId(), k -> new ArrayList<>()).add(a);
            }
        }
        List<Owing> owing = perPatient.entrySet().stream()
                .map(e -> {
                    Patient p = byId.get(e.getKey());
                    List<OwedSession> sessions = e.getValue().stream()
                            .map(a -> new OwedSession(a.getId(), a.getStartsAt(), AppointmentService.priceOf(a, p)))
                            .toList();
                    int total = sessions.stream().map(OwedSession::price).filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
                    int unpriced = (int) sessions.stream().filter(s -> s.price() == null).count();
                    return new Owing(p.getId(), p.getName(), p.getPhone(), sessions, total, unpriced);
                })
                // Who owes most first; then by name.
                .sorted((a, b) -> a.total() != b.total() ? Integer.compare(b.total(), a.total()) : a.name().compareTo(b.name()))
                .toList();

        List<PaidSession> paidSessions = paid.stream()
                .map(a -> new PaidSession(a.getId(), byId.containsKey(a.getPatientId()) ? byId.get(a.getPatientId()).getName() : "",
                        a.getStartsAt(), a.getPrice(), a.getPaidMethod(), a.getPaidAt()))
                .toList();
        int monthTotal = paidSessions.stream().map(PaidSession::price).filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
        return new Overview(owing, owing.stream().mapToInt(Owing::total).sum(),
                new Month(month.toString(), monthTotal, paidSessions));
    }

    /** Marks one session paid: how, and for how much (none: its own or the patient's price). */
    @Transactional
    public void pay(Long therapistId, Long appointmentId, String method, Integer price) {
        checkMethod(method);
        Appointment a = calendar.booked(therapistId, appointmentId);
        if (a.getPaidAt() != null) {
            throw new Errors.Conflict("Already paid");
        }
        Integer amount = price != null ? checkPrice(price) : AppointmentService.priceOf(a, patients.get(therapistId, a.getPatientId()));
        a.pay(amount, method, clock.instant());
    }

    /** Undoes a payment marked by mistake. */
    @Transactional
    public void unpay(Long therapistId, Long appointmentId) {
        Appointment a = appointments.findByIdAndTherapistId(appointmentId, therapistId).orElseThrow(Errors.NotFound::new);
        a.unpay();
    }

    /** Everything a patient owes so far, paid at once (a patient who pays for the month). Returns how many. */
    @Transactional
    public int payAll(Long therapistId, Long patientId, String method) {
        checkMethod(method);
        Patient p = patients.get(therapistId, patientId);
        Instant now = clock.instant();
        List<Appointment> owed = appointments.findUnpaid(therapistId, now).stream()
                .filter(a -> a.getPatientId().equals(p.getId()))
                .toList();
        owed.forEach(a -> a.pay(AppointmentService.priceOf(a, p), method, now));
        return owed.size();
    }

    private Map<Long, Patient> patientsOf(Long therapistId, List<Appointment> a, List<Appointment> b) {
        List<Long> ids = java.util.stream.Stream.concat(a.stream(), b.stream()).map(Appointment::getPatientId).distinct().toList();
        return patientRows.findAllById(ids).stream()
                .filter(p -> p.getTherapistId().equals(therapistId))
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
    }

    private static void checkMethod(String method) {
        if (method == null || !METHODS.contains(method)) {
            throw new Errors.BadRequest("Paid by bit, cash, transfer or other");
        }
    }

    private static Integer checkPrice(Integer price) {
        if (price < 0 || price > MAX_PRICE) {
            throw new Errors.BadRequest("A price is 0 to " + MAX_PRICE + " shekels");
        }
        return price;
    }
}
