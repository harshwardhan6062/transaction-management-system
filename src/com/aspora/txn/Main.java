package com.aspora.txn;

import com.aspora.txn.config.AppContext;
import com.aspora.txn.config.LimitConfig;
import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.IdempotencyConflictException;
import com.aspora.txn.exception.IllegalStateTransitionException;
import com.aspora.txn.model.Account;
import com.aspora.txn.model.Transaction;
import com.aspora.txn.model.TransactionStatus;
import com.aspora.txn.model.TransactionType;
import com.aspora.txn.service.AccountService;
import com.aspora.txn.service.TransactionService;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.logging.StreamHandler;

/**
 * Scenario runner used instead of a unit-test framework (plain javac/java, no JUnit).
 * Each scenario builds a fresh AppContext so scenarios can't affect each other. Each check
 * prints PASS or FAIL, and the process exits with code 1 if any check failed.
 */
public final class Main {

    private final LimitConfig limits = new LimitConfig(new BigDecimal("1.00"), new BigDecimal("10000.00"));
    private final Duration lockTimeout = Duration.ofSeconds(5);
    private final Logger visibleLogger = stdoutLogger();
    private final Logger quietLogger = silentLogger();
    private int passed;
    private int failed;

    public static void main(String[] args) throws Exception {
        Main main = new Main();
        main.runAll();
        System.out.printf("%n%d passed, %d failed%n", main.passed, main.failed);
        System.exit(main.failed == 0 ? 0 : 1);
    }

    private void runAll() throws Exception {
        happyTransfer();
        insufficientBalance();
        overLimit();
        invalidAmount();
        sameAccount();
        unknownAccount();
        idempotentReplay();
        failedTransactionReplay();
        idempotencyConflict();
        depositAndWithdrawal();
        invalidStatusTransition();
        lockTimeout();
        concurrentRandomTransfers();
        noDeadlockOnOppositeTransfers();
    }

    // ---------------------------------------------------------------- scenarios

    private void happyTransfer() {
        section("Happy transfer");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));
        Account b = ctx.accountService().createAccount(money("50.00"));

        Transaction txn = ctx.transactionService().transfer("k1", a.getId(), b.getId(), money("30.00"));

        check("status is COMPLETED", txn.getStatus() == TransactionStatus.COMPLETED, txn);
        check("source debited to 70.00", equal(a.getBalance(), "70.00"), a.getBalance());
        check("destination credited to 80.00", equal(b.getBalance(), "80.00"), b.getBalance());
        check("retrievable by id", ctx.transactionService().getTransaction(txn.getId()).orElse(null) == txn, txn.getId());
    }

    private void insufficientBalance() {
        section("Insufficient balance");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("10.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));

        Transaction txn = ctx.transactionService().transfer("k1", a.getId(), b.getId(), money("20.00"));

        expectFailure(txn, ErrorCode.INSUFFICIENT_BALANCE);
        check("balances untouched", equal(a.getBalance(), "10.00") && equal(b.getBalance(), "0.00"),
                a.getBalance() + " / " + b.getBalance());
    }

    private void overLimit() {
        section("Over per-transaction limit (max 10000.00)");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("50000.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));

        expectFailure(ctx.transactionService().transfer("k1", a.getId(), b.getId(), money("10000.01")), ErrorCode.LIMIT_EXCEEDED);
        expectFailure(ctx.transactionService().transfer("k2", a.getId(), b.getId(), money("0.50")), ErrorCode.LIMIT_EXCEEDED);
        check("balance untouched", equal(a.getBalance(), "50000.00"), a.getBalance());
    }

    private void invalidAmount() {
        section("Invalid amount (null, zero, negative, 3 decimals)");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));
        TransactionService txns = ctx.transactionService();

        expectFailure(txns.transfer("k-null", a.getId(), b.getId(), null), ErrorCode.INVALID_AMOUNT);
        expectFailure(txns.transfer("k-zero", a.getId(), b.getId(), money("0")), ErrorCode.INVALID_AMOUNT);
        expectFailure(txns.transfer("k-negative", a.getId(), b.getId(), money("-5.00")), ErrorCode.INVALID_AMOUNT);
        expectFailure(txns.transfer("k-scale", a.getId(), b.getId(), money("1.001")), ErrorCode.INVALID_AMOUNT);
        check("balance untouched", equal(a.getBalance(), "100.00"), a.getBalance());
    }

    private void sameAccount() {
        section("Same source and destination");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));

        expectFailure(ctx.transactionService().transfer("k1", a.getId(), a.getId(), money("10.00")), ErrorCode.SAME_ACCOUNT);
        check("balance untouched", equal(a.getBalance(), "100.00"), a.getBalance());
    }

    private void unknownAccount() {
        section("Unknown account");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));

        expectFailure(ctx.transactionService().transfer("k1", a.getId(), "no-such-account", money("10.00")), ErrorCode.ACCOUNT_NOT_FOUND);
        expectFailure(ctx.transactionService().transfer("k2", "no-such-account", a.getId(), money("10.00")), ErrorCode.ACCOUNT_NOT_FOUND);
        check("balance untouched", equal(a.getBalance(), "100.00"), a.getBalance());
    }

    private void idempotentReplay() {
        section("Idempotent replay (same key, same payload)");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));

        Transaction first = ctx.transactionService().transfer("pay-1", a.getId(), b.getId(), money("25.00"));
        // Same amount written with a different scale is still the same payload.
        Transaction second = ctx.transactionService().transfer("pay-1", a.getId(), b.getId(), money("25.0"));

        check("same transaction returned", first == second, first.getId() + " vs " + second.getId());
        check("money moved only once", equal(a.getBalance(), "75.00") && equal(b.getBalance(), "25.00"),
                a.getBalance() + " / " + b.getBalance());
    }

    private void failedTransactionReplay() {
        section("Replay of a FAILED transaction is returned as-is");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("10.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));

        Transaction first = ctx.transactionService().transfer("pay-1", a.getId(), b.getId(), money("50.00"));
        ctx.transactionService().deposit("top-up", a.getId(), money("100.00"));
        Transaction retry = ctx.transactionService().transfer("pay-1", a.getId(), b.getId(), money("50.00"));

        check("retry returns the original FAILED transaction", retry == first && retry.getStatus() == TransactionStatus.FAILED, retry);
        check("retry did not move money (new key required)", equal(a.getBalance(), "110.00"), a.getBalance());
    }

    private void idempotencyConflict() {
        section("Idempotency conflict (same key, different payload)");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));

        ctx.transactionService().transfer("pay-1", a.getId(), b.getId(), money("25.00"));
        try {
            ctx.transactionService().transfer("pay-1", a.getId(), b.getId(), money("99.00"));
            check("IdempotencyConflictException thrown", false, "no exception");
        } catch (IdempotencyConflictException e) {
            check("IdempotencyConflictException thrown", e.getErrorCode() == ErrorCode.IDEMPOTENCY_CONFLICT, e.getMessage());
        }
        check("second payload not processed", equal(a.getBalance(), "75.00"), a.getBalance());
    }

    private void depositAndWithdrawal() {
        section("Deposit and withdrawal");
        AppContext ctx = newContext(visibleLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("100.00"));
        TransactionService txns = ctx.transactionService();

        Transaction deposit = txns.deposit("d1", a.getId(), money("25.50"));
        check("deposit COMPLETED, balance 125.50",
                deposit.getStatus() == TransactionStatus.COMPLETED && equal(a.getBalance(), "125.50"), a.getBalance());

        Transaction withdrawal = txns.withdraw("w1", a.getId(), money("40.00"));
        check("withdrawal COMPLETED, balance 85.50",
                withdrawal.getStatus() == TransactionStatus.COMPLETED && equal(a.getBalance(), "85.50"), a.getBalance());

        expectFailure(txns.withdraw("w2", a.getId(), money("1000.00")), ErrorCode.INSUFFICIENT_BALANCE);
        expectFailure(txns.deposit("d2", "no-such-account", money("10.00")), ErrorCode.ACCOUNT_NOT_FOUND);
        check("balance unchanged by failed operations", equal(a.getBalance(), "85.50"), a.getBalance());
    }

    private void invalidStatusTransition() {
        section("Invalid status transitions are rejected");
        Transaction txn = new Transaction("t1", TransactionType.TRANSFER, "a", "b", money("1.00"), "k", Instant.now());

        expectIllegalTransition(txn, TransactionStatus.COMPLETED); // PENDING -> COMPLETED skips PROCESSING
        txn.transitionTo(TransactionStatus.PROCESSING, Instant.now());
        txn.transitionTo(TransactionStatus.COMPLETED, Instant.now());
        expectIllegalTransition(txn, TransactionStatus.PROCESSING); // COMPLETED is terminal
        expectIllegalTransition(txn, TransactionStatus.FAILED);
    }

    private void lockTimeout() throws Exception {
        section("Lock timeout fails the transaction instead of blocking forever");
        AppContext ctx = newContext(visibleLogger, Duration.ofMillis(100));
        Account a = ctx.accountService().createAccount(money("100.00"));
        Account b = ctx.accountService().createAccount(money("0.00"));
        ExecutorService other = Executors.newSingleThreadExecutor();

        // Hold A's lock on this thread. The transfer must run on another thread, because
        // ReentrantLock would let this thread take its own lock again.
        a.getLock().lock();
        try {
            Transaction txn = other.submit(() ->
                    ctx.transactionService().transfer("k1", a.getId(), b.getId(), money("10.00"))).get();
            expectFailure(txn, ErrorCode.LOCK_TIMEOUT);
        } finally {
            a.getLock().unlock();
            other.shutdown();
        }
        check("balances untouched", equal(a.getBalance(), "100.00") && equal(b.getBalance(), "0.00"),
                a.getBalance() + " / " + b.getBalance());
    }

    private void concurrentRandomTransfers() throws Exception {
        section("Concurrency: 1000 random transfers between A, B, C on 16 threads");
        AppContext ctx = newContext(quietLogger, lockTimeout);
        AccountService accountService = ctx.accountService();
        List<Account> accounts = List.of(
                accountService.createAccount(money("1000.00")),
                accountService.createAccount(money("1000.00")),
                accountService.createAccount(money("1000.00")));

        // Build every request up front with a seeded Random so the run is reproducible
        // and threads don't share a Random.
        Random random = new Random(42);
        List<String[]> requests = new ArrayList<>();
        List<BigDecimal> amounts = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            int from = random.nextInt(3);
            int to = (from + 1 + random.nextInt(2)) % 3; // always a different account
            requests.add(new String[]{"c-" + i, accounts.get(from).getId(), accounts.get(to).getId()});
            amounts.add(BigDecimal.valueOf(100 + random.nextInt(9901), 2)); // 1.00 .. 100.00
        }

        List<Transaction> results = runConcurrently(16, requests, amounts, ctx.transactionService());

        BigDecimal total = accounts.stream().map(Account::getBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
        long completed = results.stream().filter(t -> t.getStatus() == TransactionStatus.COMPLETED).count();
        long failedCount = results.size() - completed;
        System.out.printf("    (%d completed, %d failed for insufficient balance)%n", completed, failedCount);

        check("total money conserved (3000.00)", equal(total, "3000.00"), total);
        check("no balance is negative", accounts.stream().allMatch(acc -> acc.getBalance().signum() >= 0),
                accounts.stream().map(Account::getBalance).toList());
        check("every transaction finished COMPLETED or FAILED", results.stream().allMatch(t -> t.getStatus().isTerminal()), "");
        check("the only failures are INSUFFICIENT_BALANCE", results.stream()
                .filter(t -> t.getStatus() == TransactionStatus.FAILED)
                .allMatch(t -> t.getFailureReason().startsWith(ErrorCode.INSUFFICIENT_BALANCE.name())), "");

        // Stronger than conservation: replaying only the COMPLETED transfers from the opening
        // balances must give exactly each final balance, so no update was lost.
        Map<String, BigDecimal> expected = new HashMap<>();
        accounts.forEach(acc -> expected.put(acc.getId(), money("1000.00")));
        for (Transaction t : results) {
            if (t.getStatus() == TransactionStatus.COMPLETED) {
                expected.merge(t.getSourceAccountId(), t.getAmount().negate(), BigDecimal::add);
                expected.merge(t.getDestinationAccountId(), t.getAmount(), BigDecimal::add);
            }
        }
        check("each balance matches the ledger of completed transfers", accounts.stream()
                .allMatch(acc -> acc.getBalance().compareTo(expected.get(acc.getId())) == 0), expected);
    }

    private void noDeadlockOnOppositeTransfers() throws Exception {
        section("Deadlock: 500 A->B and 500 B->A at the same time");
        AppContext ctx = newContext(quietLogger, lockTimeout);
        Account a = ctx.accountService().createAccount(money("10000.00"));
        Account b = ctx.accountService().createAccount(money("10000.00"));

        List<String[]> requests = new ArrayList<>();
        List<BigDecimal> amounts = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            boolean aToB = i % 2 == 0;
            requests.add(new String[]{"d-" + i, aToB ? a.getId() : b.getId(), aToB ? b.getId() : a.getId()});
            amounts.add(money("1.00"));
        }

        List<Transaction> results = runConcurrently(16, requests, amounts, ctx.transactionService());

        // A deadlock would show up as LOCK_TIMEOUT failures (tryLock gives up), not as a hang.
        check("all 1000 transfers COMPLETED", results.stream().allMatch(t -> t.getStatus() == TransactionStatus.COMPLETED),
                results.stream().filter(t -> t.getStatus() != TransactionStatus.COMPLETED).findFirst().orElse(null));
        check("balances back to 10000.00 each", equal(a.getBalance(), "10000.00") && equal(b.getBalance(), "10000.00"),
                a.getBalance() + " / " + b.getBalance());
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Submits every transfer to a pool, holding them all behind a start gate so they really
     * do run at the same time. Waits (with an upper bound) for all of them to finish.
     */
    private List<Transaction> runConcurrently(int threads, List<String[]> requests, List<BigDecimal> amounts,
                                              TransactionService txns) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Transaction>> futures = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            String[] r = requests.get(i);
            BigDecimal amount = amounts.get(i);
            futures.add(pool.submit(() -> {
                startGate.await();
                return txns.transfer(r[0], r[1], r[2], amount);
            }));
        }
        startGate.countDown();
        pool.shutdown();
        boolean finished = pool.awaitTermination(60, TimeUnit.SECONDS);
        check("all tasks finished within 60s (nothing hung)", finished, "");

        List<Transaction> results = new ArrayList<>();
        for (Future<Transaction> f : futures) {
            results.add(f.get());
        }
        return results;
    }

    private AppContext newContext(Logger logger, Duration timeout) {
        return new AppContext(limits, timeout, logger);
    }

    private void expectFailure(Transaction txn, ErrorCode code) {
        boolean ok = txn.getStatus() == TransactionStatus.FAILED
                && txn.getFailureReason() != null
                && txn.getFailureReason().startsWith(code.name());
        check("FAILED with " + code, ok, txn);
    }

    private void expectIllegalTransition(Transaction txn, TransactionStatus target) {
        TransactionStatus before = txn.getStatus();
        try {
            txn.transitionTo(target, Instant.now());
            check(before + " -> " + target + " rejected", false, "transition was allowed");
        } catch (IllegalStateTransitionException e) {
            check(before + " -> " + target + " rejected", txn.getStatus() == before, e.getMessage());
        }
    }

    private void check(String name, boolean condition, Object detail) {
        if (condition) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name + "  -> " + detail);
        }
    }

    private void section(String title) {
        System.out.println();
        System.out.println("== " + title);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static boolean equal(BigDecimal actual, String expected) {
        return actual.compareTo(new BigDecimal(expected)) == 0;
    }

    /** Failure logs go to stdout, one line each, so they show up next to the scenario that caused them. */
    private static Logger stdoutLogger() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        SimpleFormatter oneLine = new SimpleFormatter() {
            @Override
            public String format(LogRecord record) {
                return "    [log " + record.getLevel() + "] " + record.getMessage() + System.lineSeparator();
            }
        };
        Handler handler = new StreamHandler(System.out, oneLine) {
            @Override
            public synchronized void publish(LogRecord record) {
                super.publish(record);
                flush();
            }
        };
        logger.addHandler(handler);
        return logger;
    }

    /** The concurrency scenarios produce hundreds of expected failures, so their logs are switched off. */
    private static Logger silentLogger() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setLevel(Level.OFF);
        return logger;
    }
}
