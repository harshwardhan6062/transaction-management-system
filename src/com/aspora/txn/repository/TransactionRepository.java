package com.aspora.txn.repository;

import com.aspora.txn.model.Transaction;

import java.util.Optional;

/**
 * Storage for transactions behind an interface, so the query side (get by id) doesn't
 * depend on how transactions are stored.
 */
public interface TransactionRepository {

    void save(Transaction transaction);

    Optional<Transaction> findById(String id);
}
