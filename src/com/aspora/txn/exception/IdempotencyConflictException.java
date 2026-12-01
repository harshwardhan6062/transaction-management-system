package com.aspora.txn.exception;

/**
 * Thrown when a client reuses an idempotency key with a different payload. This is
 * almost certainly a client bug, so we refuse loudly instead of guessing which request
 * the client meant.
 */
public class IdempotencyConflictException extends TransactionException {

    public IdempotencyConflictException(String idempotencyKey, String existingTransactionId) {
        super(ErrorCode.IDEMPOTENCY_CONFLICT,
                "Idempotency key '" + idempotencyKey + "' was already used for transaction "
                        + existingTransactionId + " with a different payload");
    }
}
