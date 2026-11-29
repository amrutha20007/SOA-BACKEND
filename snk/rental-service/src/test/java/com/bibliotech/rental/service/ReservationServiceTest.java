package com.bibliotech.rental.service;

import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.dto.AvailabilityResponse;
import com.bibliotech.rental.dto.ReservationResponse;
import com.bibliotech.rental.entity.Rental;
import com.bibliotech.rental.entity.Reservation;
import com.bibliotech.rental.entity.ReservationStatus;
import com.bibliotech.rental.exception.ForbiddenOperationException;
import com.bibliotech.rental.exception.ResourceNotFoundException;
import com.bibliotech.rental.exception.ServiceUnavailableException;
import com.bibliotech.rental.repository.RentalRepository;
import com.bibliotech.rental.repository.ReservationRepository;
import feign.FeignException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests for the reservation rules, with the database and Book service mocked. */
class ReservationServiceTest {

    private final ReservationRepository reservations = mock(ReservationRepository.class);
    private final RentalRepository rentals = mock(RentalRepository.class);
    private final BookClient books = mock(BookClient.class);
    private final ReservationService service = new ReservationService(reservations, rentals, books);

    private void stock(int available) {
        when(books.checkAvailability(10L))
                .thenReturn(new AvailabilityResponse(10L, "Book", available, 1, available > 0));
    }

    private Reservation waiting(long id, String user) {
        Reservation r = new Reservation("ID-" + user, user, 10L, "Book");
        r.setId(id);
        return r;
    }

    @Test
    void reservesAnUnavailableBookAndGivesAQueuePosition() {
        stock(0);
        when(reservations.save(any(Reservation.class))).thenAnswer(call -> {
            Reservation r = call.getArgument(0);
            r.setId(5L);
            return r;
        });
        when(reservations.countByBookIdAndStatusAndIdLessThan(10L, ReservationStatus.WAITING, 5L)).thenReturn(1L);

        ReservationResponse response = service.reserve(10L, "asha", "S1");

        assertThat(response.status()).isEqualTo(ReservationStatus.WAITING);
        assertThat(response.queuePosition()).isEqualTo(2);
        assertThat(response.studentId()).isEqualTo("S1");
    }

    @Test
    void cannotReserveABookThatHasAFreeCopy() {
        stock(1);
        assertThatThrownBy(() -> service.reserve(10L, "asha", "S1"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("borrow the book");
        verify(reservations, never()).save(any());
    }

    @Test
    void cannotReserveTwice() {
        when(reservations.findFirstByStudentUsernameAndBookIdAndStatusIn(eq("asha"), eq(10L), any()))
                .thenReturn(Optional.of(waiting(1, "asha")));
        assertThatThrownBy(() -> service.reserve(10L, "asha", "S1"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already have an open reservation");
        verify(reservations, never()).save(any());
    }

    @Test
    void cannotReserveABookAlreadyBorrowed() {
        when(rentals.findActiveRentalByUsernameAndBookId(eq("asha"), eq(10L), any()))
                .thenReturn(Optional.of(new Rental("S1", "asha", 10L, "Book", LocalDate.now(), LocalDate.now())));
        assertThatThrownBy(() -> service.reserve(10L, "asha", "S1"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already borrowed");
    }

    @Test
    void unknownBookIsReportedAsNotFound() {
        when(books.checkAvailability(10L)).thenThrow(mock(FeignException.NotFound.class));
        assertThatThrownBy(() -> service.reserve(10L, "asha", "S1")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void bookServiceDownIsReportedAsUnavailable() {
        when(books.checkAvailability(10L)).thenThrow(new RuntimeException("connection refused"));
        assertThatThrownBy(() -> service.reserve(10L, "asha", "S1")).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void oneReturnedCopyGoesToTheLongestWaitingStudent() {
        Reservation first = waiting(1, "asha");
        Reservation second = waiting(2, "ravi");
        when(reservations.findByBookIdAndStatusOrderByIdAsc(10L, ReservationStatus.WAITING))
                .thenReturn(List.of(first, second));

        assertThat(service.assignFreeCopies(10L, 1)).containsExactly(first);
        assertThat(first.getStatus()).isEqualTo(ReservationStatus.READY);
        assertThat(second.getStatus()).isEqualTo(ReservationStatus.WAITING);
    }

    @Test
    void studentWhoAlreadyHoldsTheBookIsSkipped() {
        Reservation first = waiting(1, "asha");
        Reservation second = waiting(2, "ravi");
        when(reservations.findByBookIdAndStatusOrderByIdAsc(10L, ReservationStatus.WAITING))
                .thenReturn(List.of(first, second));
        when(rentals.findActiveRentalByUsernameAndBookId(eq("asha"), eq(10L), any()))
                .thenReturn(Optional.of(new Rental("S1", "asha", 10L, "Book", LocalDate.now(), LocalDate.now())));

        assertThat(service.assignFreeCopies(10L, 1)).containsExactly(second);
    }

    @Test
    void heldCopyCannotBeTakenBySomeoneElse() {
        when(reservations.countByBookIdAndStatus(10L, ReservationStatus.READY)).thenReturn(1L);
        assertThatThrownBy(() -> service.checkMayBorrow("other", 10L, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("waitlist");
    }

    @Test
    void studentWithAReadyReservationMayBorrow() {
        Reservation own = waiting(1, "asha");
        own.markReady();
        when(reservations.findFirstByStudentUsernameAndBookIdAndStatusIn(eq("asha"), eq(10L), any()))
                .thenReturn(Optional.of(own));
        when(reservations.countByBookIdAndStatus(10L, ReservationStatus.READY)).thenReturn(1L);

        service.checkMayBorrow("asha", 10L, 1);
        service.markFulfilled("asha", 10L);

        assertThat(own.getStatus()).isEqualTo(ReservationStatus.FULFILLED);
    }

    @Test
    void studentCannotCancelSomeoneElsesReservation() {
        when(reservations.findById(1L)).thenReturn(Optional.of(waiting(1, "asha")));
        assertThatThrownBy(() -> service.cancel(1L, "ravi", false)).isInstanceOf(ForbiddenOperationException.class);
        verify(reservations, never()).save(any());
    }

    @Test
    void cancelledReservationCannotBeCancelledAgain() {
        Reservation r = waiting(1, "asha");
        r.close(ReservationStatus.CANCELLED);
        when(reservations.findById(1L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.cancel(1L, "asha", false)).isInstanceOf(IllegalStateException.class);
        verify(books, never()).checkAvailability(anyLong());
    }
}
