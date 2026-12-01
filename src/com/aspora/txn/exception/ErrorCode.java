package com.aspora.txn.exception;

/**
 * Machine-readable failure categories. They exist so callers, logs and tests can tell
 * failures apart by category instead of parsing message text.
 */
public enum ErrorCode {
    INVALID_AMOUNT,
    LIMIT_EXCEEDED,
    ACCOUNT_NOT_FOUND,
    SAME_ACCOUNT,
    INSUFFICIENT_BALANCE,
    IDEMPOTENCY_CONFLICT,
    LOCK_TIMEOUT,
    INVALID_STATE_TRANSITION
}
