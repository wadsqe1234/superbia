package com.superbia.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JDK checks for the HUD marker ordering/expiry state; no Minecraft client bootstrap needed. */
class TotemActivationStateTest {
    private static final Field PENDING_UNTIL;

    static {
        try {
            PENDING_UNTIL = TotemActivationState.class.getDeclaredField("advancedPendingUntil");
            PENDING_UNTIL.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static void setPending(long value) throws IllegalAccessException {
        PENDING_UNTIL.setLong(null, value);
    }

    @AfterEach
    void clearMarker() throws IllegalAccessException {
        setPending(0L);
    }

    @Test
    void markIsConsumedExactlyOnce() {
        assertFalse(TotemActivationState.consumeAdvancedTotem());
        TotemActivationState.markAdvancedTotem();
        assertTrue(TotemActivationState.consumeAdvancedTotem());
        assertFalse(TotemActivationState.consumeAdvancedTotem());
    }

    @Test
    void markedDeadlineIsFiveSecondsFromNow() throws IllegalAccessException {
        long before = System.currentTimeMillis();
        TotemActivationState.markAdvancedTotem();
        long after = System.currentTimeMillis();
        long deadline = PENDING_UNTIL.getLong(null);
        assertTrue(deadline >= before + 5000L);
        assertTrue(deadline <= after + 5000L);
    }

    @Test
    void expiredOrZeroMarkerIsRejectedAndCleared() throws IllegalAccessException {
        setPending(System.currentTimeMillis() - 1L);
        assertFalse(TotemActivationState.consumeAdvancedTotem());
        assertEqualsZero(PENDING_UNTIL.getLong(null));
        setPending(0L);
        assertFalse(TotemActivationState.consumeAdvancedTotem());
    }

    private static void assertEqualsZero(long value) {
        org.junit.jupiter.api.Assertions.assertEquals(0L, value);
    }
}
