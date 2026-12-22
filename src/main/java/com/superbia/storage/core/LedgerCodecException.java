package com.superbia.storage.core;

/** Thrown when a persisted drive ledger blob is malformed or corrupted. */
public class LedgerCodecException extends RuntimeException {
    public LedgerCodecException(String message) {
        super(message);
    }

    public LedgerCodecException(String message, Throwable cause) {
        super(message, cause);
    }
}
