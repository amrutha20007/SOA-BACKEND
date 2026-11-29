package com.bibliotech.rental.entity;

/** WAITING in the queue, READY (a copy is held), then FULFILLED (borrowed) or CANCELLED. */
public enum ReservationStatus {
    WAITING,
    READY,
    FULFILLED,
    CANCELLED
}
