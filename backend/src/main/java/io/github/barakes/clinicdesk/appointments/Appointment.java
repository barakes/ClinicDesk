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

    /** When its reminder was sent; cleared when the session moves (the reminder said the old time). */
    @Column(name = "reminded_at")
    private Instant remindedAt;

    /** The patient's answer through the link in the reminder: "coming" or "cancel"; empty until then. */
    @Column(length = 10)
    private String response;

    @Column(name = "responded_at")
    private Instant respondedAt;

    /** This session's price when it differs from the patient's usual one; once paid, what was paid. */
    @Column
    private Integer price;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** bit, cash, transfer or other. */
    @Column(name = "paid_method", length = 10)
    private String paidMethod;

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
        if (!startsAt.equals(this.startsAt)) {
            // A new time: the old reminder and the patient's answer were about the old one.
            this.remindedAt = null;
            this.response = null;
            this.respondedAt = null;
        }
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    public void answer(String response, Instant at) {
        this.response = response;
        this.respondedAt = at;
    }

    public void pay(Integer price, String method, Instant at) {
        this.price = price;
        this.paidMethod = method;
        this.paidAt = at;
    }

    public void unpay() {
        this.paidMethod = null;
        this.paidAt = null;
    }

    public void markReminded(Instant at) {
        this.remindedAt = at;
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

    public Instant getRemindedAt() {
        return remindedAt;
    }

    public String getResponse() {
        return response;
    }

    public Integer getPrice() {
        return price;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public String getPaidMethod() {
        return paidMethod;
    }
}
