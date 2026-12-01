package com.aspora.txn.logging;

import com.aspora.txn.model.Transaction;

import java.util.logging.Logger;

/**
 * Writes one structured line per failed transaction. Failure logging lives in one class
 * so every failure gets the same fields: txnId, type, accounts, amount, reason, timestamp.
 * The JUL Logger is injected, not static, so callers decide where the output goes.
 */
public class TransactionLogger {

    private final Logger logger;

    public TransactionLogger(Logger logger) {
        this.logger = logger;
    }

    public void logFailure(Transaction txn) {
        logger.warning(() -> String.format(
                "Transaction FAILED txnId=%s type=%s source=%s destination=%s amount=%s reason=\"%s\" at=%s",
                txn.getId(), txn.getType(), txn.getSourceAccountId(), txn.getDestinationAccountId(),
                txn.getAmount(), txn.getFailureReason(), txn.getUpdatedAt()));
    }
}
