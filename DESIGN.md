# Design

```
caller ─► TransactionService ─┬─► IdempotencyStore.putIfAbsent(key)        (claim key or replay)
                              ├─► ProcessorRegistry ─► Transfer|Deposit|WithdrawalProcessor
                              │                         └─ validators(): Amount→Limit→SameAccount→Exists→Balance
                              ├─► AccountLocker (sorted ids, tryLock+timeout) ─► Account.lock
                              ├─► Transaction.transitionTo (TransactionStatus transition map)
                              └─► TransactionLogger (JUL)      repositories: ConcurrentHashMap behind interfaces
```

**Patterns.** *Strategy*: one `TransactionProcessor` per type, so a new type means a new processor plus one registry line, with no change to the service (Deposit/Withdrawal show this). *Chain of validators*: one rule per class, and each processor lists its own chain. *State machine*: `TransactionStatus` holds the only map of allowed transitions; `transitionTo` throws `IllegalStateTransitionException` on any other move. *Repository*: interfaces with in-memory implementations, so storage can be swapped. *Composition root*: `AppContext` wires everything through constructors, with no static state.

**Flow.** claim key → PENDING → validate (no locks) → lock → PROCESSING → validate again → execute → COMPLETED → unlock (in `finally`). Any exception → FAILED + reason + log line.

**Concurrency.** Each account has its own `ReentrantLock`, so unrelated accounts run in parallel. Locks are always taken in ascending account-id order: A→B and B→A both lock min(A,B) first, so a circular wait (deadlock) can't happen. `tryLock(timeout)` turns heavy contention into `LOCK_TIMEOUT` instead of a hung thread. Validators run twice: the first pass, without locks, rejects bad requests cheaply; the second pass, under the locks, is the one that counts, because the balance may have changed between the first check and taking the lock (check-then-act race). `Account.debit/credit` throw if the caller doesn't hold the lock.

**Idempotency.** `ConcurrentHashMap.putIfAbsent(key, newTxn)` is atomic: exactly one caller claims a key and processes it. A later call with the same payload (amounts compared with `compareTo`) gets the stored transaction back and nothing is re-processed. A different payload throws `IdempotencyConflictException`. A FAILED transaction is returned as-is; to retry, the client sends a new key.

| Scenario | Handling | Class |
|---|---|---|
| null / ≤0 / >2 decimals | FAILED `INVALID_AMOUNT` | AmountValidator |
| below min / above max | FAILED `LIMIT_EXCEEDED` | LimitValidator + LimitConfig |
| unknown account | FAILED `ACCOUNT_NOT_FOUND` | AccountExistsValidator |
| same source and destination | FAILED `SAME_ACCOUNT` | SameAccountValidator |
| overdraft, incl. race between check and debit | FAILED `INSUFFICIENT_BALANCE` (checked again under lock) | BalanceValidator, TransactionService |
| opposite transfers at the same time | sorted lock order, no deadlock | AccountLocker |
| lock contention | FAILED `LOCK_TIMEOUT`, locks already taken are released | AccountLocker |
| retry, same / different payload | return original / `IdempotencyConflictException` | TransactionService, IdempotencyStore |
| illegal status change | `IllegalStateTransitionException` | Transaction, TransactionStatus |

**Trade-offs.** All state is in memory and lost on restart. The idempotency map grows forever (it needs a TTL). A retry that arrives while the original is still running gets back the in-flight (PROCESSING) transaction. Validating twice costs a little CPU but keeps the code simple. A transfer is safe without a rollback step only because the debit can't fail after the in-lock re-check and a credit is a plain addition.

**Scaling.** *DB locking*: `SELECT … FOR UPDATE` on both rows in id order, or optimistic locking (a `version` column with `UPDATE … WHERE version=?` and a retry). The idempotency key becomes a unique index. *Double-entry ledger*: append-only debit/credit entries per transaction; the balance is derived from them, which makes it auditable and makes reversals easy. *Partitioning*: shard accounts by id; transfers across shards go through a saga or outbox. *Async*: accept, store as PENDING, and enqueue (Kafka/SQS); workers process each partition in order and clients poll the status or get a webhook.
