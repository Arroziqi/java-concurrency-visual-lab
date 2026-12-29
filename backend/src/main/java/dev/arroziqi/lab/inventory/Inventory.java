package dev.arroziqi.lab.inventory;

/** A finite stock that many threads try to reserve from, one unit at a time. */
public interface Inventory {

    /** @return true when one unit was reserved, false when the stock is exhausted */
    boolean tryReserve(ReservationProbe probe) throws InterruptedException;

    int remaining();
}
