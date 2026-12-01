package com.aspora.txn.repository;

import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Account;

import java.util.Optional;

/**
 * Storage for accounts behind an interface, so the in-memory map can later be swapped
 * for a database without touching validators, processors or services.
 */
public interface AccountRepository {

    void save(Account account);

    Optional<Account> findById(String id);

    /** Lookup for callers that treat a missing account as a business failure. */
    default Account getRequired(String id) {
        return findById(id).orElseThrow(() ->
                new ValidationException(ErrorCode.ACCOUNT_NOT_FOUND, "Account " + id + " not found"));
    }
}
