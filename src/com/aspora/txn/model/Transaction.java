package com.aspora.txn.model;

import com.aspora.txn.exception.IllegalStateTransitionException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * One money-movement request and its outcome.
 *
 * <p>It is created (as PENDING) before validation, so even rejected requests get an id,
 * a FAILED status and a reason. That gives an audit trail and a stable answer for
 * idempotent retries. Request fields are immutable; status, failureReason and updatedAt
 * change only through {@link #transitionTo} / {@link #markFailed}, which enforce the
 * lifecycle in {@link TransactionStatus}.
 *
 * <p>sourceAccountId is the account the transaction acts on: the debited account for
 * TRANSFER/WITHDRAWAL, the credited account for DEPOSIT. destinationAccountId is only
 * set for TRANSFER.
 */
public class Transaction {

    private final String id;
    private final TransactionType type;
    private final String sourceAccountId;
    private final String destinationAccountId;
    private final BigDecimal amount;
    private final String idempotencyKey;
    private final Instant createdAt;

    // volatile: written by the processing thread, read by any thread that looks the transaction up.
    private volatile TransactionStatus status = TransactionStatus.PENDING;
    private volatile String failureReason;
    private volatile Instant updatedAt;

    public Transaction(String id, TransactionType type, String sourceAccountId, String destinationAccountId,
                       BigDecimal amount, String idempotencyKey, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        // Account ids and amount aren't checked here on purpose: the validators reject
        // bad values and record the reason on this transaction.
        this.sourceAccountId = sourceAccountId;
        this.destinationAccountId = destinationAccountId;
        this.amount = amount;
        this.updatedAt = createdAt;
    }

    public synchronized void transitionTo(TransactionStatus target, Instant at) {
        requireAllowed(target);
        this.updatedAt = at;
        this.status = target;
    }

    public synchronized void markFailed(String reason, Instant at) {
        requireAllowed(TransactionStatus.FAILED);
        // Write the reason before the status, so a reader that sees FAILED also sees why.
        this.failureReason = reason;
        transitionTo(TransactionStatus.FAILED, at);
    }

    /** True when a retry carries the same request this transaction was created from. */
    public boolean hasSamePayload(TransactionType type, String sourceAccountId,
                                  String destinationAccountId, BigDecimal amount) {
        return this.type == type
                && Objects.equals(this.sourceAccountId, sourceAccountId)
                && Objects.equals(this.destinationAccountId, destinationAccountId)
                && sameAmount(this.amount, amount);
    }

    private static boolean sameAmount(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == b;
        }
        // compareTo, not equals: 10.0 and 10.00 are the same amount of money.
        return a.compareTo(b) == 0;
    }

    private void requireAllowed(TransactionStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateTransitionException(id, status, target);
        }
    }

    public String getId() { return id; }
    public TransactionType getType() { return type; }
    public String getSourceAccountId() { return sourceAccountId; }
    public String getDestinationAccountId() { return destinationAccountId; }
    public BigDecimal getAmount() { return amount; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public TransactionStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public Instant getUpdatedAt() { return updatedAt; }

    @Override
    public String toString() {
        return "Transaction{id=" + id + ", type=" + type + ", source=" + sourceAccountId
                + ", destination=" + destinationAccountId + ", amount=" + amount
                + ", status=" + status + (failureReason == null ? "" : ", reason=" + failureReason) + "}";
    }
}
