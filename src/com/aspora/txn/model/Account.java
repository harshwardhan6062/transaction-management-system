package com.aspora.txn.model;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A balance holder that owns its own lock.
 *
 * <p>Each account has its own lock so transactions on unrelated accounts run in parallel;
 * only transactions sharing an account wait for each other. Invariants: the balance is
 * never negative, and it only changes while the current thread holds this account's lock.
 */
public class Account {

    private final String id;
    private final ReentrantLock lock = new ReentrantLock();

    // volatile so the lock-free first validation pass sees a recent value.
    // Writes still only happen under the lock (enforced in debit/credit).
    private volatile BigDecimal balance;

    public Account(String id, BigDecimal initialBalance) {
        this.id = Objects.requireNonNull(id, "id");
        Objects.requireNonNull(initialBalance, "initialBalance");
        if (initialBalance.signum() < 0) {
            throw new IllegalArgumentException("Initial balance cannot be negative");
        }
        this.balance = initialBalance;
    }

    public String getId() {
        return id;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public ReentrantLock getLock() {
        return lock;
    }

    public void debit(BigDecimal amount) {
        requireLockHeld();
        // Last line of defence only: BalanceValidator has already re-checked the balance
        // inside the lock, so getting here would mean a bug, not a user error.
        if (balance.compareTo(amount) < 0) {
            throw new IllegalStateException("Debit would make balance of account " + id + " negative");
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        requireLockHeld();
        balance = balance.add(amount);
    }

    private void requireLockHeld() {
        if (!lock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Balance of account " + id + " changed without holding its lock");
        }
    }
}
