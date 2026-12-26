package com.superbia.bomb;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JDK multi-owner tests for target TicketStorage add-once/remove-last decisions. */
class OwnedSharedClaimsTest {
    @Test
    void duplicateOwnerClaimIsIdempotentAndSecondOwnerSharesPhysicalTicket() {
        OwnedSharedClaims<Long, String> claims = new OwnedSharedClaims<>();
        OwnedSharedClaims.Acquired first = claims.acquire(1L, "chunk-a");
        OwnedSharedClaims.Acquired duplicate = claims.acquire(1L, "chunk-a");
        OwnedSharedClaims.Acquired second = claims.acquire(2L, "chunk-a");
        assertTrue(first.registered());
        assertTrue(first.physicalAdd());
        assertFalse(duplicate.registered());
        assertFalse(duplicate.physicalAdd());
        assertTrue(second.registered());
        assertFalse(second.physicalAdd());
        assertEquals(2, claims.refCount("chunk-a"));
        assertEquals(2, claims.activeOwners());

        OwnedSharedClaims.Released firstRelease = claims.release(1L, "chunk-a");
        assertTrue(firstRelease.released());
        assertFalse(firstRelease.physicalRemove());
        assertEquals(1, claims.refCount("chunk-a"));
        assertFalse(claims.owns(1L, "chunk-a"));
        assertTrue(claims.owns(2L, "chunk-a"));
        assertFalse(claims.release(1L, "chunk-a").released());

        OwnedSharedClaims.Released lastRelease = claims.release(2L, "chunk-a");
        assertTrue(lastRelease.released());
        assertTrue(lastRelease.physicalRemove());
        assertEquals(0, claims.refCount("chunk-a"));
        assertEquals(0, claims.activeOwners());
    }

    @Test
    void releaseOwnerReturnsOnlyResourcesWhoseLastHolderLeft() {
        OwnedSharedClaims<String, Integer> claims = new OwnedSharedClaims<>();
        claims.acquire("A", 1);
        claims.acquire("A", 2);
        claims.acquire("B", 2);
        claims.acquire("B", 3);
        assertEquals(2, claims.ownedKeyCount("A"));
        assertEquals(1, claims.refCount(1));
        assertEquals(2, claims.refCount(2));
        assertEquals(1, claims.refCount(3));

        OwnedSharedClaims.OwnerRelease<Integer> a = claims.releaseOwner("A");
        assertEquals(2, a.releasedCount());
        assertEquals(List.of(1), a.physicalRemovals());
        assertEquals(0, claims.refCount(1));
        assertEquals(1, claims.refCount(2));
        assertEquals(1, claims.refCount(3));
        assertFalse(claims.owns("A", 2));
        assertTrue(claims.owns("B", 2));

        OwnedSharedClaims.OwnerRelease<Integer> b = claims.releaseOwner("B");
        assertEquals(2, b.releasedCount());
        assertEquals(List.of(2, 3), b.physicalRemovals());
        assertEquals(0, claims.distinctResources());
        assertEquals(0, claims.activeOwners());
        assertEquals(0, claims.releaseOwner("B").releasedCount());
        assertTrue(claims.releaseOwner("missing").physicalRemovals().isEmpty());
    }
}
