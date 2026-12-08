package io.github.barakes.clinicdesk.appointments;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    Optional<Appointment> findByIdAndTherapistId(Long id, Long therapistId);

    /** Booked appointments of a therapist that start inside [from, to). */
    @Query("""
            select a from Appointment a
            where a.therapistId = :therapistId and a.status = 'booked'
              and a.startsAt >= :from and a.startsAt < :to
            order by a.startsAt""")
    List<Appointment> findBooked(Long therapistId, Instant from, Instant to);

    /** A booked appointment of this therapist that overlaps [start, end), other than `except`. */
    @Query("""
            select count(a) > 0 from Appointment a
            where a.therapistId = :therapistId and a.status = 'booked'
              and a.startsAt < :end and a.endsAt > :start and a.id <> :except""")
    boolean overlaps(Long therapistId, Instant start, Instant end, Long except);

    /** Booked sessions that ended before `now` and aren't paid: what patients still owe. */
    @Query("""
            select a from Appointment a
            where a.therapistId = :therapistId and a.status = 'booked' and a.paidAt is null and a.endsAt <= :now
            order by a.startsAt""")
    List<Appointment> findUnpaid(Long therapistId, Instant now);

    /** Sessions paid in [from, to), by when they were paid. */
    @Query("""
            select a from Appointment a
            where a.therapistId = :therapistId and a.paidAt >= :from and a.paidAt < :to
            order by a.paidAt""")
    List<Appointment> findPaid(Long therapistId, Instant from, Instant to);

    /** The rest of a weekly session, from one appointment on. */
    @Query("""
            select a from Appointment a
            where a.therapistId = :therapistId and a.seriesId = :seriesId and a.status = 'booked'
              and a.startsAt >= :from
            order by a.startsAt""")
    List<Appointment> findSeriesFrom(Long therapistId, UUID seriesId, Instant from);
}
