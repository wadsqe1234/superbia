package com.superbia.api.storage;

import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.StorageLimits;

import java.util.function.IntSupplier;

/**
 * Pure-Java single-insert accounting used by {@link StorageApi}. Kept free of Minecraft types so
 * the simulate/commit rules can be unit tested directly.
 */
final class StorageLedgerWriter {
    private StorageLedgerWriter() {}

    /**
     * Simulates first and, unless {@code simulate}, performs exactly one real ledger insert.
     *
     * @param existingTypeId known global type id, or a negative value when the type is new
     * @param predictedTypeId id that a new type is expected to receive from the allocator
     * @param allocator called only for a real new-type insert; returns the actually assigned id
     * @return accepted amount (simulation) or amount actually inserted (real)
     */
    static long insert(ChannelLedger ledger, int existingTypeId, int predictedTypeId, long amount,
                       boolean simulate, IntSupplier allocator) {
        if (ledger == null || amount <= 0L) {
            return 0L;
        }
        int targetTypeId = existingTypeId;
        long acceptable;
        if (targetTypeId < 0) {
            if (ledger.totalCount() >= StorageLimits.MAX_TOTAL_COUNT
                    || !ledger.hasFreeTypeSlotOnSomeDrive()) {
                return 0L;
            }
            acceptable = ledger.insert(predictedTypeId, amount, true);
            if (acceptable <= 0L || simulate) {
                return acceptable;
            }
            if (allocator == null) {
                return 0L;
            }
            int allocated = allocator.getAsInt();
            if (allocated != predictedTypeId) {
                return 0L;
            }
            targetTypeId = allocated;
        } else {
            if (ledger.totalCount() >= StorageLimits.MAX_TOTAL_COUNT) {
                return 0L;
            }
            acceptable = ledger.insert(targetTypeId, amount, true);
            if (acceptable <= 0L || simulate) {
                return acceptable;
            }
        }
        return ledger.insert(targetTypeId, acceptable, false);
    }
}
