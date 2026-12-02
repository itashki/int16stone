package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UploadBudgetTest {
    private static final long RATE = 1000, CAP = 4000;

    @Test
    void aFullBucketEmptiesAndRefillsAtTheRate() {
        UploadBudget b = new UploadBudget();
        assertTrue(b.take(0, 3000, RATE, CAP));
        assertFalse(b.take(0, 2000, RATE, CAP)); // 1000 left
        assertEquals(1000, b.wait(0, 2000, RATE, CAP));
        assertFalse(b.take(999, 2000, RATE, CAP));
        assertTrue(b.take(1000, 2000, RATE, CAP));
        assertEquals(0, b.wait(1_000_000, 4000, RATE, CAP)); // never more than the capacity
        assertTrue(b.take(1_000_000, 4000, RATE, CAP));
        assertFalse(b.take(1_000_000, 1, RATE, CAP));
    }

    @Test
    void aRefusalTakesNothing() {
        UploadBudget b = new UploadBudget();
        assertTrue(b.take(0, 2000, RATE, CAP));
        for (int i = 0; i < 100; i++) assertFalse(b.take(0, 2001, RATE, CAP));
        assertTrue(b.take(0, 2000, RATE, CAP));
    }

    @Test
    void tinyUploadsCostTheMinimum() {
        UploadBudget b = new UploadBudget();
        long cap = 10L * UploadBudget.MIN_COST;
        for (int i = 0; i < 10; i++) assertTrue(b.take(0, 0, RATE, cap));
        assertFalse(b.take(0, 0, RATE, cap));
    }

    @Test
    void anUploadBiggerThanTheBucketTakesAFullOne() {
        UploadBudget b = new UploadBudget();
        assertTrue(b.take(0, 1_000_000, RATE, CAP));
        assertFalse(b.take(3999, 1_000_000, RATE, CAP));
        assertTrue(b.take(4000, 1_000_000, RATE, CAP));
    }

    @Test
    void theBucketHoldsAFullCard() {
        assertEquals(131072, UploadBudget.capacity(1024, 131072));
        assertEquals(4 * 65536, UploadBudget.capacity(65536, 131072));
    }

    @Test
    void aClockThatGoesBackRefillsNothing() {
        UploadBudget b = new UploadBudget();
        assertTrue(b.take(5000, 4000, RATE, CAP));
        assertFalse(b.take(1000, 2000, RATE, CAP));
    }
}
