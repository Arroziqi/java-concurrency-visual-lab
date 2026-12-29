package dev.arroziqi.lab.checkout;

import java.util.UUID;

/** @param replayed true when this is the stored answer to an earlier request with the same key */
public record Reservation(UUID id, long productId, ReservationStatus status, boolean replayed) {
}
