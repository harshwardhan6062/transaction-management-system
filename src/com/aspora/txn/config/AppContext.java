package com.aspora.txn.config;

import com.aspora.txn.logging.TransactionLogger;
import com.aspora.txn.processor.DepositProcessor;
import com.aspora.txn.processor.ProcessorRegistry;
import com.aspora.txn.processor.TransferProcessor;
import com.aspora.txn.processor.WithdrawalProcessor;
import com.aspora.txn.repository.AccountRepository;
import com.aspora.txn.repository.InMemoryAccountRepository;
import com.aspora.txn.repository.InMemoryIdempotencyStore;
import com.aspora.txn.repository.InMemoryTransactionRepository;
import com.aspora.txn.service.AccountLocker;
import com.aspora.txn.service.AccountService;
import com.aspora.txn.service.TransactionService;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.logging.Logger;

/**
 * Composition root: the only place objects are created and wired together. Every other
 * class receives its dependencies through its constructor (no framework, no static
 * state), and each new AppContext is a fully independent system.
 */
public final class AppContext {

    private final AccountService accountService;
    private final TransactionService transactionService;

    public AppContext(LimitConfig limits, Duration lockTimeout, Logger logger) {
        AccountRepository accounts = new InMemoryAccountRepository();

        // Registering a new transaction type = adding one line here.
        ProcessorRegistry processors = new ProcessorRegistry(List.of(
                new TransferProcessor(accounts, limits),
                new DepositProcessor(accounts, limits),
                new WithdrawalProcessor(accounts, limits)));

        this.accountService = new AccountService(accounts);
        this.transactionService = new TransactionService(
                accounts,
                new InMemoryTransactionRepository(),
                new InMemoryIdempotencyStore(),
                processors,
                new AccountLocker(lockTimeout),
                new TransactionLogger(logger),
                Clock.systemUTC());
    }

    public AccountService accountService() {
        return accountService;
    }

    public TransactionService transactionService() {
        return transactionService;
    }
}
