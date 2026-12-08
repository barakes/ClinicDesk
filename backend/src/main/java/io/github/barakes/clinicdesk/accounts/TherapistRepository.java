package io.github.barakes.clinicdesk.accounts;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TherapistRepository extends JpaRepository<Therapist, Long> {

    Optional<Therapist> findByEmail(String email);

    boolean existsByEmail(String email);
}
