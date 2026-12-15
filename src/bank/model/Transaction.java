package bank.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public final class Transaction {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private final long id;
    private final LocalDateTime timestamp;
    private final TransactionType type;
    private final Long fromAccountId;
    private final Long toAccountId;
    private final BigDecimal amount;
    private final TransactionStatus status;
    private final String threadName;
    private final String details;

    public Transaction(
            long id,
            LocalDateTime timestamp,
            TransactionType type,
            Long fromAccountId,
            Long toAccountId,
            BigDecimal amount,
            TransactionStatus status,
            String threadName,
            String details
    ) {
        this.id = id;
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp не может быть null");
        this.type = Objects.requireNonNull(type, "type не может быть null");
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = Objects.requireNonNull(amount, "amount не может быть null");
        this.status = Objects.requireNonNull(status, "status не может быть null");
        this.threadName = Objects.requireNonNull(threadName, "threadName не может быть null");
        this.details = details == null ? "" : details;
    }

    public long getId() {
        return id;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public TransactionType getType() {
        return type;
    }

    public Long getFromAccountId() {
        return fromAccountId;
    }

    public Long getToAccountId() {
        return toAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public String getThreadName() {
        return threadName;
    }

    public String getDetails() {
        return details;
    }

    @Override
    public String toString() {
        String fromStr = fromAccountId != null ? "#" + fromAccountId : "-";
        String toStr = toAccountId != null ? "#" + toAccountId : "-";
        return String.format(
                "[TX-%06d] %s | %-15s | %-9s | %5s -> %-5s | %12s | %-18s | %s",
                id,
                timestamp.format(FORMATTER),
                type.getDescription(),
                status.getDescription(),
                fromStr,
                toStr,
                amount.toPlainString(),
                threadName,
                details
        );
    }
}
