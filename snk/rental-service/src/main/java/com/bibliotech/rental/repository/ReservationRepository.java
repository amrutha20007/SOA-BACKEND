package com.bibliotech.rental.repository;

import com.bibliotech.rental.entity.Reservation;
import com.bibliotech.rental.entity.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Queue order is the order of the ids: first come, first served. */
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findByStudentUsernameOrderByIdDesc(String studentUsername);

    List<Reservation> findByBookIdAndStatusInOrderByIdAsc(Long bookId, Collection<ReservationStatus> statuses);

    List<Reservation> findByBookIdAndStatusOrderByIdAsc(Long bookId, ReservationStatus status);

    Optional<Reservation> findFirstByStudentUsernameAndBookIdAndStatusIn(
            String studentUsername, Long bookId, Collection<ReservationStatus> statuses);

    long countByBookIdAndStatus(Long bookId, ReservationStatus status);

    long countByBookIdAndStatusAndIdLessThan(Long bookId, ReservationStatus status, Long id);
}
