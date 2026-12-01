package com.aspora.txn.processor;

import com.aspora.txn.model.Transaction;
import com.aspora.txn.model.TransactionType;
import com.aspora.txn.validation.Validator;

import java.util.List;

/**
 * Strategy for one transaction type. Everything type-specific lives behind this interface:
 * which rules apply, which accounts to lock, and how balances move. That's why
 * TransactionService never needs to change when a type is added.
 */
public interface TransactionProcessor {

    TransactionType type();

    /** Rules for this type, run in order, before and again after the locks are taken. */
    List<Validator> validators();

    /** Ids of the accounts whose balances {@link #execute} will change. */
    List<String> accountsToLock(Transaction transaction);

    /** Moves the money. The caller must already hold the locks of {@link #accountsToLock}. */
    void execute(Transaction transaction);
}
