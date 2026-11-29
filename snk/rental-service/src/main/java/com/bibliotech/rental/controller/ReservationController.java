package com.bibliotech.rental.controller;

import com.bibliotech.rental.dto.ReservationRequest;
import com.bibliotech.rental.dto.ReservationResponse;
import com.bibliotech.rental.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ReservationResponse> reserve(
            @Valid @RequestBody ReservationRequest request,
            Authentication authentication,
            @RequestAttribute(value = "studentId", required = false) String studentId) {
        ReservationResponse response =
                reservationService.reserve(request.getBookId(), authentication.getName(), studentId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/my")
    public List<ReservationResponse> myReservations(Authentication authentication) {
        return reservationService.myReservations(authentication.getName());
    }

    @GetMapping("/{id}")
    public ReservationResponse getReservation(@PathVariable("id") Long id, Authentication authentication) {
        return reservationService.getReservation(id, authentication.getName(), isStaff(authentication));
    }

    @GetMapping("/book/{bookId}")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    public List<ReservationResponse> waitlist(@PathVariable("bookId") Long bookId) {
        return reservationService.waitlist(bookId);
    }

    @DeleteMapping("/{id}")
    public ReservationResponse cancel(@PathVariable("id") Long id, Authentication authentication) {
        return reservationService.cancel(id, authentication.getName(), isStaff(authentication));
    }

    private boolean isStaff(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")
                        || authority.getAuthority().equals("ROLE_LIBRARIAN"));
    }
}
