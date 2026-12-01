package com.aspora.txn.exception;

/**
 * Base class for every domain failure. It exists so the service can catch one type and
 * turn it into a FAILED transaction with an error code. It is unchecked because the
 * caller can't do anything useful at each call site.
 */
public abstract class TransactionException extends RuntimeException {

    private final ErrorCode errorCode;

    protected TransactionException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
