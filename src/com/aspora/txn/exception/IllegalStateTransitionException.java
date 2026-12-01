package com.aspora.txn.exception;

import com.aspora.txn.model.TransactionStatus;

/**
 * Thrown when code tries to move a transaction along an edge the lifecycle doesn't
 * allow (e.g. COMPLETED -> PROCESSING). It exists so lifecycle bugs fail fast instead
 * of silently corrupting a transaction's history.
 */
public class IllegalStateTransitionException extends TransactionException {

    public IllegalStateTransitionException(String transactionId, TransactionStatus from, TransactionStatus to) {
        super(ErrorCode.INVALID_STATE_TRANSITION,
                "Transaction " + transactionId + " cannot move from " + from + " to " + to);
    }
}
