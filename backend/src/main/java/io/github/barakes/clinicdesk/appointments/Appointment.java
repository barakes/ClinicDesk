package io.github.barakes.clinicdesk.appointments;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A session in the calendar: who, from when until when. Cancelled ones stay, marked. */
@Entity
@Table(name = "appointments")
public class Appointment {

    public static final String BOOKED = "booked";
    public static final String CANCELLED = "cancelled";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "therapist_id", nullable = false)
    private Long therapistId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "series_id")
    private UUID seriesId;

    @Column(nullable = false, length = 10)
    private String status = BOOKED;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Appointment() {
    }

    public Appointment(Long therapistId, Long patientId, Instant startsAt, Instant endsAt, UUID seriesId, Instant createdAt) {
        this.therapistId = therapistId;
        this.patientId = patientId;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.seriesId = seriesId;
        this.createdAt = createdAt;
    }

    public void moveTo(Instant startsAt, Instant endsAt) {
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    public void cancel() {
        this.status = CANCELLED;
    }

    public Long getId() {
        return id;
    }

    public Long getTherapistId() {
        return therapistId;
    }

    public Long getPatientId() {
        return patientId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public UUID getSeriesId() {
        return seriesId;
    }

    public String getStatus() {
        return status;
    }
}
