package com.aspora.txn.service;

import com.aspora.txn.exception.LockTimeoutException;
import com.aspora.txn.model.Account;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Acquires and releases the locks of several accounts. All of the deadlock-prevention
 * logic lives in this one class so it can be reviewed on its own.
 */
public class AccountLocker {

    private final Duration timeout;

    public AccountLocker(Duration timeout) {
        this.timeout = timeout;
    }

    /**
     * Locks every account, always in ascending id order.
     *
     * @return the locked accounts, to be passed to {@link #unlockAll} in a finally block
     * @throws LockTimeoutException if a lock isn't free within the timeout (nothing stays locked)
     */
    public List<Account> lockInOrder(Collection<Account> accounts) {
        // Deadlock prevention: every thread takes locks in the same global (id) order.
        // A->B and B->A both lock the smaller id first, so a thread holding one lock can
        // never be waiting on a thread that holds the other. No cycle means no deadlock.
        List<Account> ordered = accounts.stream()
                .distinct()
                .sorted(Comparator.comparing(Account::getId))
                .toList();

        List<Account> acquired = new ArrayList<>();
        try {
            for (Account account : ordered) {
                // tryLock with a timeout instead of lock(): under heavy contention we fail
                // the transaction cleanly instead of blocking the thread forever.
                if (!account.getLock().tryLock(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    throw new LockTimeoutException("Timed out after " + timeout.toMillis()
                            + "ms waiting for lock on account " + account.getId());
                }
                acquired.add(account);
            }
            return acquired;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            unlockAll(acquired);
            throw new LockTimeoutException("Interrupted while waiting for account locks");
        } catch (RuntimeException e) {
            // Release any locks taken before the failure, or they would leak.
            unlockAll(acquired);
            throw e;
        }
    }

    public void unlockAll(List<Account> lockedAccounts) {
        for (int i = lockedAccounts.size() - 1; i >= 0; i--) {
            lockedAccounts.get(i).getLock().unlock();
        }
    }
}
