package bank.exception;

public class AccountNotFoundException extends BankException {
    private static final long serialVersionUID = 1L;
    private final long accountId;

    public AccountNotFoundException(long accountId) {
        super("Счёт с идентификатором " + accountId + " не найден");
        this.accountId = accountId;
    }

    public long getAccountId() {
        return accountId;
    }
}
