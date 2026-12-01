package com.aspora.txn.validation;

import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Account;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.repository.AccountRepository;

/**
 * Enforces "no overdraft" on the debited (source) account. This is the only validator
 * whose answer can change while a request waits for a lock, which is why the service
 * runs the chain a second time once the locks are held.
 */
public class BalanceValidator implements Validator {

    private final AccountRepository accounts;

    public BalanceValidator(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public void validate(Transaction transaction) {
        Account source = accounts.getRequired(transaction.getSourceAccountId());
        if (source.getBalance().compareTo(transaction.getAmount()) < 0) {
            throw new ValidationException(ErrorCode.INSUFFICIENT_BALANCE,
                    "Account " + source.getId() + " has " + source.getBalance().toPlainString()
                            + ", needs " + transaction.getAmount().toPlainString());
        }
    }
}
