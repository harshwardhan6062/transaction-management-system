package com.aspora.txn.model;

import java.util.Map;
import java.util.Set;

/**
 * Transaction lifecycle states. The allowed transitions live in one map here, so the
 * whole state machine can be read (and changed) in one place.
 */
public enum TransactionStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED;

    // COMPLETED and FAILED are terminal. Extension point: a reversal feature would add
    // REVERSED and the edge COMPLETED -> REVERSED here, and nowhere else.
    private static final Map<TransactionStatus, Set<TransactionStatus>> ALLOWED_TRANSITIONS = Map.of(
            PENDING, Set.of(PROCESSING, FAILED),
            PROCESSING, Set.of(COMPLETED, FAILED),
            COMPLETED, Set.of(),
            FAILED, Set.of());

    public boolean canTransitionTo(TransactionStatus target) {
        return ALLOWED_TRANSITIONS.get(this).contains(target);
    }

    public boolean isTerminal() {
        return ALLOWED_TRANSITIONS.get(this).isEmpty();
    }
}
