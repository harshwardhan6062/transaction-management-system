package com.aspora.txn.exception;

/**
 * Thrown when account locks can't be acquired in time. It exists so lock contention
 * fails the transaction cleanly instead of blocking a thread forever.
 */
public class LockTimeoutException extends TransactionException {

    public LockTimeoutException(String message) {
        super(ErrorCode.LOCK_TIMEOUT, message);
    }
}
