package com.bibliotech.rental.service;

import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.client.FineClient;
import com.bibliotech.rental.dto.*;
import com.bibliotech.rental.entity.Rental;
import com.bibliotech.rental.entity.RentalStatus;
import com.bibliotech.rental.entity.Reservation;
import com.bibliotech.rental.exception.DuplicateBorrowException;
import com.bibliotech.rental.exception.ForbiddenOperationException;
import com.bibliotech.rental.exception.ResourceNotFoundException;
import com.bibliotech.rental.exception.ServiceUnavailableException;
import feign.FeignException;
import com.bibliotech.rental.repository.RentalRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RentalService {

    private static final Logger logger = LoggerFactory.getLogger(RentalService.class);

    private final RentalRepository rentalRepository;
    private final BookClient bookClient;
    private final FineClient fineClient;
    private final ReservationService reservationService;
    private final int defaultLoanDays;

    public RentalService(
            RentalRepository rentalRepository,
            BookClient bookClient,
            FineClient fineClient,
            ReservationService reservationService,
            @Value("${bibliotech.rental.default-loan-days:14}") int defaultLoanDays) {
        this.rentalRepository = rentalRepository;
        this.bookClient = bookClient;
        this.fineClient = fineClient;
        this.reservationService = reservationService;
        this.defaultLoanDays = defaultLoanDays;
    }

    @Transactional
    public RentalResponse borrowBook(BorrowRequest request, String currentUsername, String currentStudentId) {
        String effectiveUsername = (currentUsername != null && !currentUsername.isBlank())
                ? currentUsername : request.getStudentUsername();
        String effectiveStudentId = (currentStudentId != null && !currentStudentId.isBlank())
                ? currentStudentId : request.getStudentId();

        if (effectiveUsername == null || effectiveUsername.isBlank()) {
            throw new IllegalArgumentException("Student username is required to borrow a book");
        }

        if (effectiveStudentId == null || effectiveStudentId.isBlank()) {
            effectiveStudentId = effectiveUsername;
        }

        // 1. BUSINESS RULE: PREVENT DUPLICATE BORROWING
        // Check if student already has an active loan (ISSUED or OVERDUE) for the same book
        Set<RentalStatus> activeStatuses = Set.of(RentalStatus.ISSUED, RentalStatus.OVERDUE);
        Optional<Rental> existingActive = rentalRepository.findActiveRentalByUsernameAndBookId(
                effectiveUsername, request.getBookId(), activeStatuses);

        if (existingActive.isPresent()) {
            Rental active = existingActive.get();
            throw new DuplicateBorrowException(
                    "Duplicate borrowing prohibited: Student '" + effectiveUsername +
                    "' already has an active loan (#" + active.getId() + ") for book ID " + request.getBookId() +
                    " (Status: " + active.getStatus() + ", Due Date: " + active.getDueDate() + ")");
        }

        // 2. CHECK AVAILABILITY via BookClient
        AvailabilityResponse availability;
        try {
            availability = bookClient.checkAvailability(request.getBookId());
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("Book not found with ID: " + request.getBookId());
        } catch (Exception e) {
            logger.error("book-service unavailable while checking availability: {}", e.getMessage());
            throw new ServiceUnavailableException("Book service is unavailable. Please try again shortly.");
        }

        if (availability == null || !availability.isAvailable() || availability.getAvailableCopies() <= 0) {
            String title = (availability != null && availability.getTitle() != null) ? availability.getTitle() : "ID " + request.getBookId();
            throw new IllegalStateException("Book '" + title + "' currently has 0 available copies in inventory.");
        }

        // A copy held for a waitlisted student cannot be taken by someone else
        reservationService.checkMayBorrow(effectiveUsername, request.getBookId(), availability.getAvailableCopies());

        // 3. DECREMENT BOOK COPIES via BookClient
        try {
            bookClient.decrementCopies(request.getBookId());
            logger.info("Successfully decremented inventory for book ID: {}", request.getBookId());
        } catch (FeignException.Conflict e) {
            throw new IllegalStateException("No copy of this book is available right now.");
        } catch (Exception e) {
            logger.error("book-service unavailable while reserving a copy: {}", e.getMessage());
            throw new ServiceUnavailableException("Book service is unavailable. The book was not borrowed.");
        }

        // 4. CREATE RENTAL RECORD
        // A borrower may ask for a shorter loan, never a longer one than the library allows
        int loanDays = (request.getLoanDays() != null && request.getLoanDays() > 0)
                ? Math.min(request.getLoanDays(), defaultLoanDays) : defaultLoanDays;

        LocalDate issueDate = LocalDate.now();
        LocalDate dueDate = issueDate.plusDays(loanDays);

        Rental rental = new Rental(
                effectiveStudentId,
                effectiveUsername,
                request.getBookId(),
                availability.getTitle(),
                issueDate,
                dueDate
        );

        Rental saved;
        try {
            saved = rentalRepository.save(rental);
        } catch (RuntimeException e) {
            // Give the reserved copy back if the loan could not be stored
            bookClient.incrementCopies(request.getBookId());
            throw e;
        }
        reservationService.markFulfilled(effectiveUsername, request.getBookId());
        logger.info("Created rental loan #{} for student {} (book: '{}', due: {})",
                saved.getId(), effectiveUsername, saved.getBookTitle(), saved.getDueDate());

        return RentalResponse.fromEntity(saved);
    }

    @Transactional
    public RentalResponse returnBook(Long rentalId) {
        return returnBook(rentalId, null, true);
    }

    @Transactional
    public RentalResponse returnBook(Long rentalId, String currentUsername, boolean staff) {
        Rental rental = rentalRepository.findById(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental record not found with ID: " + rentalId));

        if (!staff && (currentUsername == null || !currentUsername.equals(rental.getStudentUsername()))) {
            throw new ForbiddenOperationException("You can only return your own rental records");
        }

        if (rental.getStatus() == RentalStatus.RETURNED) {
            throw new IllegalStateException("Rental #" + rentalId + " has already been returned on " + rental.getReturnDate());
        }

        LocalDate returnDate = LocalDate.now();
        boolean late = returnDate.isAfter(rental.getDueDate());
        FineResponse fine = null;
        String note = "Returned on time. No overdue penalty.";

        // 1. CHECK FOR OVERDUE & CALCULATE FINE via FineClient
        //    (done first; the Fine service keeps one fine per rental, so a retry is safe)
        if (late) {
            long overdueDays = ChronoUnit.DAYS.between(rental.getDueDate(), returnDate);
            logger.warn("Rental #{} is returned {} days overdue! Triggering fine calculation...", rentalId, overdueDays);
            try {
                fine = fineClient.calculateFine(new CalculateFineRequest(
                        rental.getId(), rental.getStudentId(), rental.getStudentUsername(), (int) overdueDays));
            } catch (Exception e) {
                logger.error("Failed to record fine via fine-service: {}", e.getMessage());
                throw new ServiceUnavailableException("Fine service is unavailable. The return was not recorded; please retry.");
            }
            note = "Returned " + overdueDays + " days late. Fine incurred: ₹" + fine.getAmount();
        }

        // 2. INCREMENT BOOK COPIES via BookClient
        AvailabilityResponse stockAfterReturn;
        try {
            stockAfterReturn = bookClient.incrementCopies(rental.getBookId());
            logger.info("Incremented inventory for book ID: {} following return", rental.getBookId());
        } catch (Exception e) {
            logger.error("Failed to increment book copies on return: {}", e.getMessage());
            throw new ServiceUnavailableException("Book service is unavailable. The return was not recorded; please retry.");
        }

        // 3. GIVE THE RETURNED COPY TO THE NEXT STUDENT ON THE WAITLIST
        if (stockAfterReturn != null && stockAfterReturn.getAvailableCopies() != null) {
            List<Reservation> ready = reservationService.assignFreeCopies(
                    rental.getBookId(), stockAfterReturn.getAvailableCopies());
            if (!ready.isEmpty()) {
                note += " Copy held for waitlist reservation #" + ready.get(0).getId() + ".";
            }
        }

        rental.setReturnDate(returnDate);
        rental.setStatus(RentalStatus.RETURNED);
        rental.setNote(note);
        if (fine != null) {
            rental.setFineId(fine.getId());
        }
        Rental saved = rentalRepository.save(rental);

        RentalResponse response = RentalResponse.fromEntity(saved);
        response.setOverdue(late);
        if (fine != null) {
            response.setFineId(fine.getId());
            response.setFineAmount(fine.getAmount());
            response.setFineStatus(fine.getStatus());
        }
        return response;
    }

    public List<RentalResponse> getRentalsByStudentId(String studentId) {
        return rentalRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
                .map(this::enrichWithFineDetails)
                .collect(Collectors.toList());
    }

    public List<RentalResponse> getRentalsByUsername(String username) {
        return rentalRepository.findByStudentUsernameOrderByCreatedAtDesc(username).stream()
                .map(this::enrichWithFineDetails)
                .collect(Collectors.toList());
    }

    public List<RentalResponse> getAllRentals() {
        return rentalRepository.findAll().stream()
                .map(this::enrichWithFineDetails)
                .collect(Collectors.toList());
    }

    public List<RentalResponse> getOverdueRentals() {
        LocalDate today = LocalDate.now();
        List<Rental> overdueList = rentalRepository.findOverdueRentals(today);
        return overdueList.stream()
                .map(r -> {
                    RentalResponse resp = RentalResponse.fromEntity(r);
                    resp.setOverdue(true);
                    return resp;
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public RentalResponse simulateOverdue(Long rentalId, int daysPastDue) {
        return simulateOverdue(rentalId, daysPastDue, null, true);
    }

    @Transactional
    public RentalResponse simulateOverdue(Long rentalId, int daysPastDue, String currentUsername, boolean staff) {
        if (daysPastDue < 1 || daysPastDue > 365) {
            throw new IllegalArgumentException("days must be between 1 and 365");
        }
        Rental rental = rentalRepository.findById(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental record not found with ID: " + rentalId));

        if (!staff && (currentUsername == null || !currentUsername.equals(rental.getStudentUsername()))) {
            throw new ForbiddenOperationException("You can only simulate overdue status for your own rental records");
        }

        if (rental.getStatus() == RentalStatus.RETURNED) {
            throw new IllegalStateException("Cannot simulate overdue on an already returned rental");
        }

        // Set dueDate to `daysPastDue` days in the past
        rental.setDueDate(LocalDate.now().minusDays(daysPastDue));
        rental.setStatus(RentalStatus.OVERDUE);
        Rental updated = rentalRepository.save(rental);

        RentalResponse response = RentalResponse.fromEntity(updated);
        response.setOverdue(true);
        response.setNote("Simulated " + daysPastDue + " days overdue for demonstration");
        return response;
    }

    private RentalResponse enrichWithFineDetails(Rental rental) {
        RentalResponse response = RentalResponse.fromEntity(rental);
        // Check dynamic overdue state
        if (rental.getStatus() != RentalStatus.RETURNED && LocalDate.now().isAfter(rental.getDueDate())) {
            response.setOverdue(true);
        }
        return response;
    }
}
