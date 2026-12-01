package com.aspora.txn.repository;

import com.aspora.txn.model.Transaction;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory idempotency store. ConcurrentHashMap.putIfAbsent is a single atomic step, so
 * no extra locking is needed to decide who owns a key.
 */
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final ConcurrentMap<String, Transaction> byKey = new ConcurrentHashMap<>();

    @Override
    public Optional<Transaction> putIfAbsent(String key, Transaction transaction) {
        return Optional.ofNullable(byKey.putIfAbsent(key, transaction));
    }
}
