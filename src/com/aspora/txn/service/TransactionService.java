package com.aspora.txn.service;

import com.aspora.txn.exception.IdempotencyConflictException;
import com.aspora.txn.exception.TransactionException;
import com.aspora.txn.logging.TransactionLogger;
import com.aspora.txn.model.Account;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.model.TransactionStatus;
import com.aspora.txn.model.TransactionType;
import com.aspora.txn.processor.ProcessorRegistry;
import com.aspora.txn.processor.TransactionProcessor;
import com.aspora.txn.repository.AccountRepository;
import com.aspora.txn.repository.IdempotencyStore;
import com.aspora.txn.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Runs one transaction from start to finish: idempotency, validation, locking, execution,
 * status changes and failure logging.
 *
 * <p>It contains no type-specific logic. Rules and balance changes come from the
 * TransactionProcessor for the type, so adding a type never changes this class.
 * Processing is synchronous: each public method returns the transaction in its final state.
 */
public class TransactionService {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final IdempotencyStore idempotencyStore;
    private final ProcessorRegistry processors;
    private final AccountLocker locker;
    private final TransactionLogger logger;
    private final Clock clock;

    public TransactionService(AccountRepository accounts, TransactionRepository transactions,
                              IdempotencyStore idempotencyStore, ProcessorRegistry processors,
                              AccountLocker locker, TransactionLogger logger, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.idempotencyStore = idempotencyStore;
        this.processors = processors;
        this.locker = locker;
        this.logger = logger;
        this.clock = clock;
    }

    public Transaction transfer(String idempotencyKey, String fromAccountId, String toAccountId, BigDecimal amount) {
        return submit(idempotencyKey, TransactionType.TRANSFER, fromAccountId, toAccountId, amount);
    }

    public Transaction deposit(String idempotencyKey, String accountId, BigDecimal amount) {
        return submit(idempotencyKey, TransactionType.DEPOSIT, accountId, null, amount);
    }

    public Transaction withdraw(String idempotencyKey, String accountId, BigDecimal amount) {
        return submit(idempotencyKey, TransactionType.WITHDRAWAL, accountId, null, amount);
    }

    public Optional<Transaction> getTransaction(String transactionId) {
        return transactions.findById(transactionId);
    }

    private Transaction submit(String idempotencyKey, TransactionType type, String sourceId,
                               String destinationId, BigDecimal amount) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
        TransactionProcessor processor = processors.get(type);
        Transaction txn = new Transaction(UUID.randomUUID().toString(), type, sourceId, destinationId,
                amount, idempotencyKey, clock.instant());

        // Claiming the key is one atomic putIfAbsent. If two identical requests race,
        // exactly one wins and processes; the loser gets the winner's transaction back.
        Optional<Transaction> existing = idempotencyStore.putIfAbsent(idempotencyKey, txn);
        if (existing.isPresent()) {
            return replay(existing.get(), idempotencyKey, type, sourceId, destinationId, amount);
        }

        transactions.save(txn);
        process(txn, processor);
        return txn;
    }

    private Transaction replay(Transaction existing, String idempotencyKey, TransactionType type,
                               String sourceId, String destinationId, BigDecimal amount) {
        if (!existing.hasSamePayload(type, sourceId, destinationId, amount)) {
            throw new IdempotencyConflictException(idempotencyKey, existing.getId());
        }
        // Same request again: return the original outcome without re-processing. A FAILED
        // transaction stays FAILED; to try again the client must send a new key.
        return existing;
    }

    private void process(Transaction txn, TransactionProcessor processor) {
        try {
            // Pass 1, no locks held: reject bad requests cheaply so they never wait for a lock.
            validate(processor, txn);

            List<Account> lockedAccounts = locker.lockInOrder(
                    processor.accountsToLock(txn).stream().map(accounts::getRequired).toList());
            try {
                txn.transitionTo(TransactionStatus.PROCESSING, clock.instant());

                // Pass 2, locks held: this is the check that counts. Between pass 1 and
                // getting the locks, another thread may have spent the balance
                // (check-then-act race). Now no one else can change these balances until
                // we unlock, so the check and the debit act on the same value.
                validate(processor, txn);
                processor.execute(txn);

                txn.transitionTo(TransactionStatus.COMPLETED, clock.instant());
            } finally {
                locker.unlockAll(lockedAccounts);
            }
        } catch (TransactionException e) {
            fail(txn, e.getErrorCode() + ": " + e.getMessage());
        } catch (RuntimeException e) {
            // Even an unexpected bug ends as FAILED, never stuck in PENDING or PROCESSING.
            fail(txn, "UNEXPECTED_ERROR: " + e);
        }
    }

    private void validate(TransactionProcessor processor, Transaction txn) {
        processor.validators().forEach(validator -> validator.validate(txn));
    }

    private void fail(Transaction txn, String reason) {
        txn.markFailed(reason, clock.instant());
        logger.logFailure(txn);
    }
}
