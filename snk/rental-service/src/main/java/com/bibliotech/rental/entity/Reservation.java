package com.bibliotech.rental.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String studentId;

    @Column(nullable = false, length = 100)
    private String studentUsername;

    @Column(nullable = false)
    private Long bookId;

    @Column(nullable = false, length = 200)
    private String bookTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status = ReservationStatus.WAITING;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime readyAt;

    private LocalDateTime closedAt;

    public Reservation() {}

    public Reservation(String studentId, String studentUsername, Long bookId, String bookTitle) {
        this.studentId = studentId;
        this.studentUsername = studentUsername;
        this.bookId = bookId;
        this.bookTitle = bookTitle;
    }

    public void markReady() {
        status = ReservationStatus.READY;
        readyAt = LocalDateTime.now();
    }

    public void close(ReservationStatus finalStatus) {
        status = finalStatus;
        closedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStudentId() { return studentId; }
    public String getStudentUsername() { return studentUsername; }
    public Long getBookId() { return bookId; }
    public String getBookTitle() { return bookTitle; }
    public ReservationStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReadyAt() { return readyAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
}
