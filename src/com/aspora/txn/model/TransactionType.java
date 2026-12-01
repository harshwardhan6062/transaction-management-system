package com.aspora.txn.model;

/**
 * Supported kinds of money movement. Each type has exactly one TransactionProcessor.
 * Adding a type means adding a constant here plus a processor; the service doesn't change.
 */
public enum TransactionType {
    TRANSFER,
    DEPOSIT,
    WITHDRAWAL
}
