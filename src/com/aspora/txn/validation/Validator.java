package com.aspora.txn.validation;

import com.aspora.txn.model.Transaction;

/**
 * One business rule. Every rule is its own small class, so each processor can list the
 * rules it needs and each rule can be read and tested on its own.
 */
public interface Validator {

    /** @throws com.aspora.txn.exception.ValidationException if the rule is broken */
    void validate(Transaction transaction);
}
