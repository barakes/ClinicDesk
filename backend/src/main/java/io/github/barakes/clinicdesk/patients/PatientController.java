package io.github.barakes.clinicdesk.patients;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.barakes.clinicdesk.accounts.CurrentTherapist;
import io.github.barakes.clinicdesk.limits.AttemptLimiter;
import io.github.barakes.clinicdesk.limits.ClientAddress;
import io.github.barakes.clinicdesk.limits.TooManyAttemptsException;

/**
 * GET    /api/patients                          -> [{id, name, phone, sessionPrice}] by name
 * POST   /api/patients       {name, phone, sessionPrice} -> 201 the patient
 * PUT    /api/patients/{id}  {name, phone, sessionPrice} -> the patient
 * DELETE /api/patients/{id}                     -> 204
 * All for the signed-in therapist's own patients only.
 */
@RestController
public class PatientController {

    public record PatientForm(String name, String phone, Integer sessionPrice) {
    }

    private final PatientService patients;
    private final CurrentTherapist current;
    private final AttemptLimiter writeLimiter;
    private final ClientAddress clientAddress;

    public PatientController(PatientService patients, CurrentTherapist current, AttemptLimiter writeLimiter,
                             ClientAddress clientAddress) {
        this.patients = patients;
        this.current = current;
        this.writeLimiter = writeLimiter;
        this.clientAddress = clientAddress;
    }

    @GetMapping("/api/patients")
    public List<PatientService.PatientView> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return patients.list(current.of(authorization).getId());
    }

    @PostMapping("/api/patients")
    @ResponseStatus(HttpStatus.CREATED)
    public PatientService.PatientView add(@RequestHeader(value = "Authorization", required = false) String authorization,
                                          @RequestBody PatientForm body, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        return patients.add(therapist, body.name(), body.phone(), body.sessionPrice());
    }

    @PutMapping("/api/patients/{id}")
    public PatientService.PatientView change(@RequestHeader(value = "Authorization", required = false) String authorization,
                                             @PathVariable Long id, @RequestBody PatientForm body,
                                             HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        return patients.change(therapist, id, body.name(), body.phone(), body.sessionPrice());
    }

    @DeleteMapping("/api/patients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestHeader(value = "Authorization", required = false) String authorization,
                       @PathVariable Long id, HttpServletRequest request) {
        Long therapist = current.of(authorization).getId();
        limit(request);
        patients.delete(therapist, id);
    }

    private void limit(HttpServletRequest request) {
        String address = clientAddress.of(request);
        if (writeLimiter.isBlocked(address)) {
            throw new TooManyAttemptsException();
        }
        writeLimiter.record(address);
    }
}
