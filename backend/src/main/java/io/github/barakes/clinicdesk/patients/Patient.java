package io.github.barakes.clinicdesk.patients;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A patient, as the clinic's secretary would know them: who, how to reach them, and what a session costs.
 * Nothing about the therapy itself is kept here, on purpose.
 */
@Entity
@Table(name = "patients")
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "therapist_id", nullable = false)
    private Long therapistId;

    @Column(nullable = false, length = 60)
    private String name;

    /** Digits, starting with 972 (see Phone). */
    @Column(nullable = false, length = 15)
    private String phone;

    /** In shekels; empty when the therapist didn't say. */
    @Column(name = "session_price")
    private Integer sessionPrice;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Patient() {
    }

    public Patient(Long therapistId, String name, String phone, Integer sessionPrice, Instant createdAt) {
        this.therapistId = therapistId;
        this.name = name;
        this.phone = phone;
        this.sessionPrice = sessionPrice;
        this.createdAt = createdAt;
    }

    public void change(String name, String phone, Integer sessionPrice) {
        this.name = name;
        this.phone = phone;
        this.sessionPrice = sessionPrice;
    }

    public Long getId() {
        return id;
    }

    public Long getTherapistId() {
        return therapistId;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public Integer getSessionPrice() {
        return sessionPrice;
    }
}
