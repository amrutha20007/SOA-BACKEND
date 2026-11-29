package com.bibliotech.rental.service;

import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.client.FineClient;
import com.bibliotech.rental.dto.AvailabilityResponse;
import com.bibliotech.rental.dto.BorrowRequest;
import com.bibliotech.rental.entity.Rental;
import com.bibliotech.rental.entity.RentalStatus;
import com.bibliotech.rental.exception.ForbiddenOperationException;
import com.bibliotech.rental.exception.ServiceUnavailableException;
import com.bibliotech.rental.repository.RentalRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** Negative cases and failure handling between services. */
class RentalServiceRulesTest {

    private final RentalRepository repository = mock(RentalRepository.class);
    private final BookClient books = mock(BookClient.class);
    private final FineClient fines = mock(FineClient.class);
    private final RentalService service = new RentalService(repository, books, fines, mock(ReservationService.class), 14);

    private Rental loan(LocalDate due) {
        Rental rental = new Rental("S1", "asha", 10L, "Book", due.minusDays(14), due);
        rental.setId(7L);
        when(repository.findById(7L)).thenReturn(Optional.of(rental));
        return rental;
    }

    @Test
    void cannotBorrowWhenNoCopiesAreLeft() {
        when(books.checkAvailability(10L)).thenReturn(new AvailabilityResponse(10L, "Book", 0, 2, false));

        assertThatThrownBy(() -> service.borrowBook(new BorrowRequest(10L, "S1", "asha"), "asha", "S1"))
                .isInstanceOf(IllegalStateException.class);
        verify(books, never()).decrementCopies(anyLong());
    }

    @Test
    void borrowFailsCleanlyWhenBookServiceIsDown() {
        when(books.checkAvailability(10L)).thenThrow(new RuntimeException("connection refused"));

        assertThatThrownBy(() -> service.borrowBook(new BorrowRequest(10L, "S1", "asha"), "asha", "S1"))
                .isInstanceOf(ServiceUnavailableException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void lateReturnIsNotRecordedWhenFineServiceIsDown() {
        Rental rental = loan(LocalDate.now().minusDays(3));
        when(fines.calculateFine(any())).thenThrow(new RuntimeException("down"));

        assertThatThrownBy(() -> service.returnBook(7L)).isInstanceOf(ServiceUnavailableException.class);
        assertThat(rental.getStatus()).isNotEqualTo(RentalStatus.RETURNED);
        verify(books, never()).incrementCopies(anyLong());
        verify(repository, never()).save(any());
    }

    @Test
    void studentCannotReturnAnotherStudentsBook() {
        loan(LocalDate.now().plusDays(3));

        assertThatThrownBy(() -> service.returnBook(7L, "ravi", false)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void requestedLoanPeriodCannotExceedLibraryLimit() {
        when(books.checkAvailability(10L)).thenReturn(new AvailabilityResponse(10L, "Book", 2, 2, true));
        when(repository.save(any(Rental.class))).thenAnswer(i -> i.getArgument(0));
        BorrowRequest request = new BorrowRequest(10L, "S1", "asha");
        request.setLoanDays(5000);

        assertThat(service.borrowBook(request, "asha", "S1").getDueDate()).isEqualTo(LocalDate.now().plusDays(14));
    }
}
