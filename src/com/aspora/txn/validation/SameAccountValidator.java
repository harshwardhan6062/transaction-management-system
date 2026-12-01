package com.aspora.txn.validation;

import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Transaction;

import java.util.Objects;

/** Rejects transfers to the same account: they would move no money and only add noise. */
public class SameAccountValidator implements Validator {

    @Override
    public void validate(Transaction transaction) {
        String source = transaction.getSourceAccountId();
        if (source != null && Objects.equals(source, transaction.getDestinationAccountId())) {
            throw new ValidationException(ErrorCode.SAME_ACCOUNT, "Source and destination are the same account " + source);
        }
    }
}
