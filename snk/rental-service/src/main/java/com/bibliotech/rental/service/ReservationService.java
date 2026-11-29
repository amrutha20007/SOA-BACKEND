package com.bibliotech.rental.service;

import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.dto.AvailabilityResponse;
import com.bibliotech.rental.dto.ReservationResponse;
import com.bibliotech.rental.entity.Reservation;
import com.bibliotech.rental.entity.ReservationStatus;
import com.bibliotech.rental.entity.RentalStatus;
import com.bibliotech.rental.exception.ForbiddenOperationException;
import com.bibliotech.rental.exception.ResourceNotFoundException;
import com.bibliotech.rental.exception.ServiceUnavailableException;
import com.bibliotech.rental.repository.RentalRepository;
import com.bibliotech.rental.repository.ReservationRepository;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Smart Book Reservation and Waitlist.
 * A student may reserve a book only when no copy is free. When copies come back,
 * the students who have waited longest get them first.
 */
@Service
public class ReservationService {

    private static final Logger logger = LoggerFactory.getLogger(ReservationService.class);
    private static final Set<ReservationStatus> OPEN = Set.of(ReservationStatus.WAITING, ReservationStatus.READY);
    private static final Set<RentalStatus> ACTIVE_LOAN = Set.of(RentalStatus.ISSUED, RentalStatus.OVERDUE);

    private final ReservationRepository reservations;
    private final RentalRepository rentals;
    private final BookClient bookClient;

    public ReservationService(ReservationRepository reservations, RentalRepository rentals, BookClient bookClient) {
        this.reservations = reservations;
        this.rentals = rentals;
        this.bookClient = bookClient;
    }

    @Transactional
    public ReservationResponse reserve(Long bookId, String username, String studentId) {
        if (reservations.findFirstByStudentUsernameAndBookIdAndStatusIn(username, bookId, OPEN).isPresent()) {
            throw new IllegalStateException("You already have an open reservation for this book");
        }
        if (rentals.findActiveRentalByUsernameAndBookId(username, bookId, ACTIVE_LOAN).isPresent()) {
            throw new IllegalStateException("You have already borrowed this book");
        }

        AvailabilityResponse book = availability(bookId);
        assignFreeCopies(bookId, book.getAvailableCopies());
        long held = reservations.countByBookIdAndStatus(bookId, ReservationStatus.READY);
        if (book.getAvailableCopies() > held) {
            throw new IllegalStateException("A copy is available now. Please borrow the book instead of reserving it");
        }

        Reservation saved = reservations.save(new Reservation(
                (studentId != null && !studentId.isBlank()) ? studentId : username,
                username, bookId, book.getTitle()));
        logger.info("Reservation #{} created for {} on book {}", saved.getId(), username, bookId);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> myReservations(String username) {
        return reservations.findByStudentUsernameOrderByIdDesc(username).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ReservationResponse getReservation(Long id, String username, boolean staff) {
        return toResponse(findOwned(id, username, staff));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> waitlist(Long bookId) {
        return reservations.findByBookIdAndStatusInOrderByIdAsc(bookId, OPEN).stream().map(this::toResponse).toList();
    }

    @Transactional
    public ReservationResponse cancel(Long id, String username, boolean staff) {
        Reservation reservation = findOwned(id, username, staff);
        if (!OPEN.contains(reservation.getStatus())) {
            throw new IllegalStateException("Reservation #" + id + " is already " + reservation.getStatus());
        }
        boolean heldACopy = reservation.getStatus() == ReservationStatus.READY;
        reservation.close(ReservationStatus.CANCELLED);
        reservations.save(reservation);

        // The held copy passes to the next student in the queue
        if (heldACopy) {
            assignFreeCopies(reservation.getBookId(), availability(reservation.getBookId()).getAvailableCopies());
        }
        return toResponse(reservation);
    }

    /**
     * Hands free copies to waiting students, oldest first.
     * @return the reservations that became READY now
     */
    @Transactional
    public List<Reservation> assignFreeCopies(Long bookId, int availableCopies) {
        long free = availableCopies - reservations.countByBookIdAndStatus(bookId, ReservationStatus.READY);
        if (free <= 0) {
            return List.of();
        }
        List<Reservation> next = reservations.findByBookIdAndStatusOrderByIdAsc(bookId, ReservationStatus.WAITING)
                .stream()
                .filter(r -> rentals.findActiveRentalByUsernameAndBookId(
                        r.getStudentUsername(), bookId, ACTIVE_LOAN).isEmpty())
                .limit(free)
                .toList();
        next.forEach(r -> {
            r.markReady();
            reservations.save(r);
            logger.info("Reservation #{} is READY for {}", r.getId(), r.getStudentUsername());
        });
        return next;
    }

    /** Stops a student from taking a copy that is held for somebody else. */
    @Transactional
    public void checkMayBorrow(String username, Long bookId, int availableCopies) {
        assignFreeCopies(bookId, availableCopies);
        Optional<Reservation> own = reservations.findFirstByStudentUsernameAndBookIdAndStatusIn(username, bookId, OPEN);
        if (own.isPresent() && own.get().getStatus() == ReservationStatus.READY) {
            return;
        }
        if (availableCopies <= reservations.countByBookIdAndStatus(bookId, ReservationStatus.READY)) {
            throw new IllegalStateException("The available copy is reserved for a student on the waitlist");
        }
    }

    /** Closes the student's reservation once the book has been borrowed. */
    @Transactional
    public void markFulfilled(String username, Long bookId) {
        reservations.findFirstByStudentUsernameAndBookIdAndStatusIn(username, bookId, OPEN).ifPresent(r -> {
            r.close(ReservationStatus.FULFILLED);
            reservations.save(r);
        });
    }

    private Reservation findOwned(Long id, String username, boolean staff) {
        Reservation reservation = reservations.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found with ID: " + id));
        if (!staff && !reservation.getStudentUsername().equals(username)) {
            throw new ForbiddenOperationException("You can only access your own reservations");
        }
        return reservation;
    }

    private AvailabilityResponse availability(Long bookId) {
        try {
            return bookClient.checkAvailability(bookId);
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("Book not found with ID: " + bookId);
        } catch (Exception e) {
            logger.error("book-service unavailable: {}", e.getMessage());
            throw new ServiceUnavailableException("Book service is unavailable. Please try again shortly.");
        }
    }

    private ReservationResponse toResponse(Reservation r) {
        Integer position = r.getStatus() == ReservationStatus.WAITING
                ? (int) reservations.countByBookIdAndStatusAndIdLessThan(
                        r.getBookId(), ReservationStatus.WAITING, r.getId()) + 1
                : null;
        return ReservationResponse.from(r, position);
    }
}
