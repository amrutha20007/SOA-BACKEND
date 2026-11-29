package com.bibliotech.rental.dto;

import com.bibliotech.rental.entity.Reservation;
import com.bibliotech.rental.entity.ReservationStatus;

import java.time.LocalDateTime;

public record ReservationResponse(
        Long id,
        Long bookId,
        String bookTitle,
        String studentUsername,
        String studentId,
        ReservationStatus status,
        Integer queuePosition,
        LocalDateTime createdAt,
        LocalDateTime readyAt) {

    public static ReservationResponse from(Reservation r, Integer queuePosition) {
        return new ReservationResponse(r.getId(), r.getBookId(), r.getBookTitle(), r.getStudentUsername(),
                r.getStudentId(), r.getStatus(), queuePosition, r.getCreatedAt(), r.getReadyAt());
    }
}
