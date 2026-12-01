package com.aspora.txn.service;

import com.aspora.txn.exception.ErrorCode;
import com.aspora.txn.exception.ValidationException;
import com.aspora.txn.model.Account;
import com.aspora.txn.repository.AccountRepository;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Entry point for creating and reading accounts. Account creation goes through here so
 * the opening balance is validated in one place and ids are always server-generated.
 */
public class AccountService {

    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public Account createAccount(BigDecimal initialBalance) {
        if (initialBalance == null || initialBalance.signum() < 0) {
            throw new ValidationException(ErrorCode.INVALID_AMOUNT, "Initial balance must be zero or positive");
        }
        if (initialBalance.stripTrailingZeros().scale() > 2) {
            throw new ValidationException(ErrorCode.INVALID_AMOUNT, "Initial balance has more than 2 decimal places");
        }
        Account account = new Account(UUID.randomUUID().toString(), initialBalance.setScale(2));
        accounts.save(account);
        return account;
    }

    public Account getAccount(String id) {
        return accounts.getRequired(id);
    }
}
