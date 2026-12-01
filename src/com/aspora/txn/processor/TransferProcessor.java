package com.aspora.txn.processor;

import com.aspora.txn.config.LimitConfig;
import com.aspora.txn.model.Account;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.model.TransactionType;
import com.aspora.txn.repository.AccountRepository;
import com.aspora.txn.validation.AccountExistsValidator;
import com.aspora.txn.validation.AmountValidator;
import com.aspora.txn.validation.BalanceValidator;
import com.aspora.txn.validation.LimitValidator;
import com.aspora.txn.validation.SameAccountValidator;
import com.aspora.txn.validation.Validator;

import java.util.List;

/** Moves money from one account to another: debits the source and credits the destination. */
public class TransferProcessor implements TransactionProcessor {

    private final AccountRepository accounts;
    private final List<Validator> validators;

    public TransferProcessor(AccountRepository accounts, LimitConfig limits) {
        this.accounts = accounts;
        // Order matters: cheap checks on the request first, then lookups, then the balance.
        this.validators = List.of(
                new AmountValidator(),
                new LimitValidator(limits),
                new SameAccountValidator(),
                new AccountExistsValidator(accounts, "source", Transaction::getSourceAccountId),
                new AccountExistsValidator(accounts, "destination", Transaction::getDestinationAccountId),
                new BalanceValidator(accounts));
    }

    @Override
    public TransactionType type() {
        return TransactionType.TRANSFER;
    }

    @Override
    public List<Validator> validators() {
        return validators;
    }

    @Override
    public List<String> accountsToLock(Transaction transaction) {
        return List.of(transaction.getSourceAccountId(), transaction.getDestinationAccountId());
    }

    @Override
    public void execute(Transaction transaction) {
        Account source = accounts.getRequired(transaction.getSourceAccountId());
        Account destination = accounts.getRequired(transaction.getDestinationAccountId());
        // The debit can't fail here (the balance was re-checked under the lock) and a credit
        // is a plain addition, so the pair can't stop half-way and leave money missing.
        source.debit(transaction.getAmount());
        destination.credit(transaction.getAmount());
    }
}
