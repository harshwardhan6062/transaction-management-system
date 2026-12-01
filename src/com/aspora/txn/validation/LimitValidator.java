package com.aspora.txn.validation;

import com.aspora.txn.config.LimitConfig;
import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Transaction;

import java.math.BigDecimal;

/**
 * Enforces the configured min/max per transaction. It must run after AmountValidator,
 * because it assumes the amount is non-null.
 */
public class LimitValidator implements Validator {

    private final LimitConfig limits;

    public LimitValidator(LimitConfig limits) {
        this.limits = limits;
    }

    @Override
    public void validate(Transaction transaction) {
        BigDecimal amount = transaction.getAmount();
        if (amount.compareTo(limits.minPerTransaction()) < 0) {
            throw new ValidationException(ErrorCode.LIMIT_EXCEEDED,
                    "Amount " + amount.toPlainString() + " is below the minimum " + limits.minPerTransaction().toPlainString());
        }
        if (amount.compareTo(limits.maxPerTransaction()) > 0) {
            throw new ValidationException(ErrorCode.LIMIT_EXCEEDED,
                    "Amount " + amount.toPlainString() + " exceeds the maximum " + limits.maxPerTransaction().toPlainString());
        }
    }
}
