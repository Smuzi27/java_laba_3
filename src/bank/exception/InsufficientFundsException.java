package bank.exception;

import java.math.BigDecimal;

public class InsufficientFundsException extends BankException {
    private static final long serialVersionUID = 1L;
    private final long accountId;
    private final BigDecimal currentBalance;
    private final BigDecimal requestedAmount;

    public InsufficientFundsException(long accountId, BigDecimal currentBalance, BigDecimal requestedAmount) {
        super(String.format(
                "Недостаточно средств на счёте #%d: баланс = %s, запрошено = %s",
                accountId, currentBalance, requestedAmount
        ));
        this.accountId = accountId;
        this.currentBalance = currentBalance;
        this.requestedAmount = requestedAmount;
    }

    public long getAccountId() {
        return accountId;
    }

    public BigDecimal getCurrentBalance() {
        return currentBalance;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }
}
