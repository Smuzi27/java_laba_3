package bank.model;

public enum TransactionType {
    ACCOUNT_CREATED("СОЗДАНИЕ СЧЁТА"),
    DEPOSIT("ПОПОЛНЕНИЕ"),
    WITHDRAW("СНЯТИЕ"),
    TRANSFER("ПЕРЕВОД");

    private final String description;

    TransactionType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
