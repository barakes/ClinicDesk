package io.github.barakes.clinicdesk.patients;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.barakes.clinicdesk.Errors;

/** A therapist's own patients: only theirs, ever. Another therapist's patient is a 404, like one that isn't there. */
@Service
public class PatientService {

    static final int MAX_NAME = 60;
    static final int MAX_PRICE = 10_000;
    /** A private clinic's list, with room to spare. */
    static final int MAX_PATIENTS = 1000;

    /** As the page shows it. */
    public record PatientView(Long id, String name, String phone, Integer sessionPrice) {
        static PatientView of(Patient p) {
            return new PatientView(p.getId(), p.getName(), p.getPhone(), p.getSessionPrice());
        }
    }

    private final PatientRepository patients;
    private final Clock clock;

    public PatientService(PatientRepository patients, Clock clock) {
        this.patients = patients;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PatientView> list(Long therapistId) {
        return patients.findByTherapistIdOrderByNameAsc(therapistId).stream().map(PatientView::of).toList();
    }

    @Transactional
    public PatientView add(Long therapistId, String name, String phone, Integer sessionPrice) {
        if (patients.countByTherapistId(therapistId) >= MAX_PATIENTS) {
            throw new Errors.BadRequest("At most " + MAX_PATIENTS + " patients");
        }
        Patient saved = patients.save(new Patient(therapistId, cleanName(name), Phone.normalize(phone),
                checkPrice(sessionPrice), clock.instant()));
        return PatientView.of(saved);
    }

    @Transactional
    public PatientView change(Long therapistId, Long id, String name, String phone, Integer sessionPrice) {
        Patient patient = get(therapistId, id);
        patient.change(cleanName(name), Phone.normalize(phone), checkPrice(sessionPrice));
        return PatientView.of(patient);
    }

    @Transactional
    public void delete(Long therapistId, Long id) {
        patients.delete(get(therapistId, id));
    }

    /** The therapist's own patient, or 404. */
    @Transactional(readOnly = true)
    public Patient get(Long therapistId, Long id) {
        return patients.findByIdAndTherapistId(id, therapistId).orElseThrow(Errors.NotFound::new);
    }

    private static String cleanName(String name) {
        String trimmed = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME) {
            throw new Errors.BadRequest("A name is 1 to " + MAX_NAME + " characters");
        }
        if (trimmed.chars().anyMatch(Character::isISOControl)) {
            throw new Errors.BadRequest("A name can't have control characters");
        }
        return trimmed;
    }

    private static Integer checkPrice(Integer price) {
        if (price != null && (price < 0 || price > MAX_PRICE)) {
            throw new Errors.BadRequest("A session's price is 0 to " + MAX_PRICE + " shekels");
        }
        return price;
    }
}
