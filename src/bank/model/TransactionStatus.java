package bank.model;

public enum TransactionStatus {
    SUCCESS("УСПЕШНО"),
    FAILED("ОТКЛОНЕНО");

    private final String description;

    TransactionStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
