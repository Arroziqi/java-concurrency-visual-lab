package dev.arroziqi.lab.inventory;

import java.util.function.IntFunction;

/** The ways this lab can guard one shared stock counter inside a single JVM. */
public enum StrategyType {
    UNSAFE(UnsafeInventory::new),
    SYNCHRONIZED(SynchronizedInventory::new),
    REENTRANT_LOCK(ReentrantLockInventory::new),
    COMPARE_AND_SET(CompareAndSetInventory::new);

    private final IntFunction<Inventory> factory;

    StrategyType(IntFunction<Inventory> factory) {
        this.factory = factory;
    }

    public Inventory create(int initialStock) {
        return factory.apply(initialStock);
    }
}
