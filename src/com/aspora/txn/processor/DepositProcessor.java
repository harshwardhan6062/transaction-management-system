package com.aspora.txn.processor;

import com.aspora.txn.config.LimitConfig;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.model.TransactionType;
import com.aspora.txn.repository.AccountRepository;
import com.aspora.txn.validation.AccountExistsValidator;
import com.aspora.txn.validation.AmountValidator;
import com.aspora.txn.validation.LimitValidator;
import com.aspora.txn.validation.Validator;

import java.util.List;

/**
 * Credits external money into one account. It exists to show that a new type is just a
 * new processor: no balance check, and only one account to lock.
 */
public class DepositProcessor implements TransactionProcessor {

    private final AccountRepository accounts;
    private final List<Validator> validators;

    public DepositProcessor(AccountRepository accounts, LimitConfig limits) {
        this.accounts = accounts;
        this.validators = List.of(
                new AmountValidator(),
                new LimitValidator(limits),
                new AccountExistsValidator(accounts, "deposit", Transaction::getSourceAccountId));
    }

    @Override
    public TransactionType type() {
        return TransactionType.DEPOSIT;
    }

    @Override
    public List<Validator> validators() {
        return validators;
    }

    @Override
    public List<String> accountsToLock(Transaction transaction) {
        return List.of(transaction.getSourceAccountId());
    }

    @Override
    public void execute(Transaction transaction) {
        accounts.getRequired(transaction.getSourceAccountId()).credit(transaction.getAmount());
    }
}
