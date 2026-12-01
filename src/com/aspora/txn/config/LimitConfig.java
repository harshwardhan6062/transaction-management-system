package com.aspora.txn.config;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Per-transaction amount limits, injected rather than hard-coded so they can differ per
 * environment (and per test) without code changes.
 */
public record LimitConfig(BigDecimal minPerTransaction, BigDecimal maxPerTransaction) {

    public LimitConfig {
        Objects.requireNonNull(minPerTransaction, "minPerTransaction");
        Objects.requireNonNull(maxPerTransaction, "maxPerTransaction");
        if (minPerTransaction.signum() <= 0 || minPerTransaction.compareTo(maxPerTransaction) > 0) {
            throw new IllegalArgumentException("Require 0 < min <= max");
        }
    }
}
