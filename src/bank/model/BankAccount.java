package bank.model;

import bank.exception.InsufficientFundsException;
import bank.exception.InvalidAmountException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

public class BankAccount {
    private final long id;
    private final String owner;
    private final ReentrantLock lock = new ReentrantLock();
    private BigDecimal balance;

    public BankAccount(long id, String owner, BigDecimal initialBalance) {
        if (owner == null || owner.trim().isEmpty()) {
            throw new InvalidAmountException("Имя владельца счёта не может быть пустым");
        }
        BigDecimal normalized = normalizeNonNegative(initialBalance);
        this.id = id;
        this.owner = owner.trim();
        this.balance = normalized;
    }

    public long getId() {
        return id;
    }

    public String getOwner() {
        return owner;
    }

    public ReentrantLock getLock() {
        return lock;
    }

    public BigDecimal getBalance() {
        lock.lock();
        try {
            return balance;
        } finally {
            lock.unlock();
        }
    }

    public BigDecimal getBalanceLocked() {
        if (!lock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Блокировка счёта #" + id + " должна быть захвачена текущим потоком");
        }
        return balance;
    }

    public BigDecimal deposit(BigDecimal amount) {
        BigDecimal normalized = normalizePositive(amount);
        lock.lock();
        try {
            return depositLocked(normalized);
        } finally {
            lock.unlock();
        }
    }

    public BigDecimal depositLocked(BigDecimal normalizedPositiveAmount) {
        if (!lock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Блокировка счёта #" + id + " должна быть захвачена текущим потоком");
        }
        balance = balance.add(normalizedPositiveAmount);
        return balance;
    }

    public BigDecimal withdraw(BigDecimal amount) {
        BigDecimal normalized = normalizePositive(amount);
        lock.lock();
        try {
            return withdrawLocked(normalized);
        } finally {
            lock.unlock();
        }
    }

    public BigDecimal withdrawLocked(BigDecimal normalizedPositiveAmount) {
        if (!lock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Блокировка счёта #" + id + " должна быть захвачена текущим потоком");
        }
        if (balance.compareTo(normalizedPositiveAmount) < 0) {
            throw new InsufficientFundsException(id, balance, normalizedPositiveAmount);
        }
        balance = balance.subtract(normalizedPositiveAmount);
        return balance;
    }

    public static BigDecimal normalizePositive(BigDecimal amount) {
        BigDecimal normalized = normalizeScale(amount);
        if (normalized.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Сумма операции должна быть строго больше нуля: " + amount);
        }
        return normalized;
    }

    public static BigDecimal normalizeNonNegative(BigDecimal amount) {
        BigDecimal normalized = normalizeScale(amount);
        if (normalized.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidAmountException("Начальный баланс не может быть отрицательным: " + amount);
        }
        return normalized;
    }

    private static BigDecimal normalizeScale(BigDecimal amount) {
        if (amount == null) {
            throw new InvalidAmountException("Сумма не может быть null");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new InvalidAmountException("Сумма не может содержать более 2 знаков после запятой: " + amount);
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    @Override
    public String toString() {
        return String.format("Account{id=#%d, owner='%s', balance=%s}", id, owner, getBalance().toPlainString());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BankAccount)) return false;
        BankAccount that = (BankAccount) o;
        return id == that.id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
