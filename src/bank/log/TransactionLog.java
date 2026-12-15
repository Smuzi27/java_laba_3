package bank.log;

import bank.model.Transaction;
import bank.model.TransactionStatus;
import bank.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

public class TransactionLog {
    private final Queue<Transaction> entries = new ConcurrentLinkedQueue<>();
    private final AtomicLong idGenerator = new AtomicLong(1);

    public Transaction record(
            TransactionType type,
            Long fromAccountId,
            Long toAccountId,
            BigDecimal amount,
            TransactionStatus status,
            String details
    ) {
        Transaction tx = new Transaction(
                idGenerator.getAndIncrement(),
                LocalDateTime.now(),
                type,
                fromAccountId,
                toAccountId,
                amount,
                status,
                Thread.currentThread().getName(),
                details
        );
        entries.add(tx);
        return tx;
    }

    public List<Transaction> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public List<Transaction> getLast(int count) {
        if (count <= 0) {
            return Collections.emptyList();
        }
        List<Transaction> snapshot = new ArrayList<>(entries);
        int fromIndex = Math.max(0, snapshot.size() - count);
        return Collections.unmodifiableList(snapshot.subList(fromIndex, snapshot.size()));
    }

    public int size() {
        return entries.size();
    }
}
