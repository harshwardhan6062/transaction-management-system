package com.aspora.txn.repository;

import com.aspora.txn.model.Transaction;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Thread-safe in-memory transaction store backed by a ConcurrentHashMap. */
public class InMemoryTransactionRepository implements TransactionRepository {

    private final Map<String, Transaction> transactions = new ConcurrentHashMap<>();

    @Override
    public void save(Transaction transaction) {
        transactions.put(transaction.getId(), transaction);
    }

    @Override
    public Optional<Transaction> findById(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(transactions.get(id));
    }
}
