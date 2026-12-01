package com.aspora.txn.validation;

import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Transaction;

import java.math.BigDecimal;

/** Rejects amounts that aren't valid money: null, zero/negative, or below one cent. */
public class AmountValidator implements Validator {

    @Override
    public void validate(Transaction transaction) {
        BigDecimal amount = transaction.getAmount();
        if (amount == null) {
            throw new ValidationException(ErrorCode.INVALID_AMOUNT, "Amount is required");
        }
        if (amount.signum() <= 0) {
            throw new ValidationException(ErrorCode.INVALID_AMOUNT, "Amount must be positive, was " + amount.toPlainString());
        }
        // stripTrailingZeros so 10.500 (really 10.50) passes but 10.505 (sub-cent) fails.
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new ValidationException(ErrorCode.INVALID_AMOUNT, "Amount has more than 2 decimal places: " + amount.toPlainString());
        }
    }
}
