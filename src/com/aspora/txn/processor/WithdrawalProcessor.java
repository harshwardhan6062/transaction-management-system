package com.aspora.txn.processor;

import com.aspora.txn.config.LimitConfig;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.model.TransactionType;
import com.aspora.txn.repository.AccountRepository;
import com.aspora.txn.validation.AccountExistsValidator;
import com.aspora.txn.validation.AmountValidator;
import com.aspora.txn.validation.BalanceValidator;
import com.aspora.txn.validation.LimitValidator;
import com.aspora.txn.validation.Validator;

import java.util.List;

/** Takes money out of one account. It reuses the same balance rule as a transfer. */
public class WithdrawalProcessor implements TransactionProcessor {

    private final AccountRepository accounts;
    private final List<Validator> validators;

    public WithdrawalProcessor(AccountRepository accounts, LimitConfig limits) {
        this.accounts = accounts;
        this.validators = List.of(
                new AmountValidator(),
                new LimitValidator(limits),
                new AccountExistsValidator(accounts, "withdrawal", Transaction::getSourceAccountId),
                new BalanceValidator(accounts));
    }

    @Override
    public TransactionType type() {
        return TransactionType.WITHDRAWAL;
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
        accounts.getRequired(transaction.getSourceAccountId()).debit(transaction.getAmount());
    }
}
