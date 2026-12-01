package com.aspora.txn.validation;

import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.repository.AccountRepository;

import java.util.function.Function;

/**
 * Checks that one account referenced by the transaction exists. Which field to check is
 * passed in, so one class serves both "source must exist" and "destination must exist",
 * and the validator doesn't need to know about transaction types.
 */
public class AccountExistsValidator implements Validator {

    private final AccountRepository accounts;
    private final String role;
    private final Function<Transaction, String> accountIdOf;

    public AccountExistsValidator(AccountRepository accounts, String role, Function<Transaction, String> accountIdOf) {
        this.accounts = accounts;
        this.role = role;
        this.accountIdOf = accountIdOf;
    }

    @Override
    public void validate(Transaction transaction) {
        String accountId = accountIdOf.apply(transaction);
        if (accounts.findById(accountId).isEmpty()) {
            throw new ValidationException(ErrorCode.ACCOUNT_NOT_FOUND, role + " account " + accountId + " not found");
        }
    }
}
