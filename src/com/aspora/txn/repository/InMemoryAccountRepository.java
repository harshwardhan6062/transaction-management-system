package com.aspora.txn.repository;

import com.aspora.txn.model.Account;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory account store. A ConcurrentHashMap makes concurrent lookups
 * safe without a global lock; balance safety comes from the per-account locks, not from here.
 */
public class InMemoryAccountRepository implements AccountRepository {

    private final Map<String, Account> accounts = new ConcurrentHashMap<>();

    @Override
    public void save(Account account) {
        accounts.put(account.getId(), account);
    }

    @Override
    public Optional<Account> findById(String id) {
        // ConcurrentHashMap throws on null keys; a missing id is just "not found" here.
        return id == null ? Optional.empty() : Optional.ofNullable(accounts.get(id));
    }
}
