package dev.arroziqi.lab.api;

import dev.arroziqi.lab.checkout.CheckoutService;
import dev.arroziqi.lab.checkout.CheckoutStrategy;
import dev.arroziqi.lab.checkout.Reservation;
import dev.arroziqi.lab.checkout.ReservationStatus;
import dev.arroziqi.lab.checkout.StockReport;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("postgres")
@RequestMapping("/api/products/{productId}")
public class CheckoutController {
    private final CheckoutService checkout;

    public CheckoutController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    /** 201 when a unit was reserved, 409 when sold out. A replayed key returns the first answer. */
    @PostMapping("/reservations")
    public ResponseEntity<Reservation> reserve(
            @PathVariable long productId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @RequestParam(defaultValue = "ATOMIC_UPDATE") CheckoutStrategy strategy) {
        Reservation reservation = checkout.reserve(productId, idempotencyKey, strategy);
        HttpStatus status = reservation.status() == ReservationStatus.CONFIRMED
                ? HttpStatus.CREATED : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(reservation);
    }

    @GetMapping("/stock")
    public StockReport stock(@PathVariable long productId) {
        return checkout.report(productId);
    }

    /** Lab only: restores the stock and deletes the product's reservations between experiments. */
    @PostMapping("/reset")
    public StockReport reset(@PathVariable long productId, @RequestParam @Min(0) @Max(100_000) int stock) {
        return checkout.reset(productId, stock);
    }
}
