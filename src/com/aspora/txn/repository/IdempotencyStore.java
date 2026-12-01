package com.aspora.txn.repository;

import com.aspora.txn.model.Transaction;

import java.util.Optional;

/**
 * Maps an idempotency key to the transaction it produced. Its one operation is an atomic
 * claim, so two racing requests with the same key can never both be processed.
 */
public interface IdempotencyStore {

    /**
     * Atomically links {@code key} to {@code transaction} if the key is unused.
     *
     * @return empty if this caller claimed the key, otherwise the transaction already linked to it
     */
    Optional<Transaction> putIfAbsent(String key, Transaction transaction);
}
