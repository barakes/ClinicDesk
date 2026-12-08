package io.github.barakes.clinicdesk.patients;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientRepository extends JpaRepository<Patient, Long> {

    List<Patient> findByTherapistIdOrderByNameAsc(Long therapistId);

    Optional<Patient> findByIdAndTherapistId(Long id, Long therapistId);

    long countByTherapistId(Long therapistId);
}
