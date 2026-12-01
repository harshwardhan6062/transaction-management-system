package com.aspora.txn.processor;

import com.aspora.txn.model.TransactionType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Looks up the processor for a transaction type. The service asks the registry instead
 * of using a switch on the type, which keeps the service closed to modification.
 */
public class ProcessorRegistry {

    private final Map<TransactionType, TransactionProcessor> byType = new EnumMap<>(TransactionType.class);

    public ProcessorRegistry(List<TransactionProcessor> processors) {
        for (TransactionProcessor processor : processors) {
            if (byType.putIfAbsent(processor.type(), processor) != null) {
                throw new IllegalArgumentException("Two processors registered for " + processor.type());
            }
        }
    }

    public TransactionProcessor get(TransactionType type) {
        TransactionProcessor processor = byType.get(type);
        if (processor == null) {
            throw new IllegalArgumentException("No processor registered for " + type);
        }
        return processor;
    }
}
