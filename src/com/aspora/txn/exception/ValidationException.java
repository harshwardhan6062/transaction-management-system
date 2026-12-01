package com.aspora.txn.exception;

/**
 * Thrown by a validator when a request breaks a business rule. The specific rule is
 * carried by the error code (INVALID_AMOUNT, INSUFFICIENT_BALANCE, ...), so one
 * exception class covers all validators.
 */
public class ValidationException extends TransactionException {

    public ValidationException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
