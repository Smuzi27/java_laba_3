package bank.service;

import bank.exception.AccountNotFoundException;
import bank.exception.InsufficientFundsException;
import bank.exception.InvalidAmountException;
import bank.log.TransactionLog;
import bank.model.BankAccount;
import bank.model.Transaction;
import bank.model.TransactionStatus;
import bank.model.TransactionType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

public class Bank {
    private final String name;
    private final ConcurrentMap<Long, BankAccount> accounts = new ConcurrentHashMap<>();
    private final AtomicLong accountIdGenerator = new AtomicLong(1);
    private final TransactionLog transactionLog = new TransactionLog();
    private final ReentrantReadWriteLock auditLock = new ReentrantReadWriteLock(true);

    public Bank(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Название банка не может быть пустым");
        }
        this.name = name.trim();
    }

    public String getName() {
        return name;
    }

    public TransactionLog getTransactionLog() {
        return transactionLog;
    }

    public BankAccount createAccount(String owner, BigDecimal initialBalance) {
        BigDecimal normalized = BankAccount.normalizeNonNegative(initialBalance);
        long id = accountIdGenerator.getAndIncrement();
        BankAccount account = new BankAccount(id, owner, normalized);

        Lock readLock = auditLock.readLock();
        readLock.lock();
        try {
            accounts.put(id, account);
            transactionLog.record(
                    TransactionType.ACCOUNT_CREATED,
                    null,
                    id,
                    normalized,
                    TransactionStatus.SUCCESS,
                    "Владелец: " + account.getOwner()
            );
            return account;
        } finally {
            readLock.unlock();
        }
    }

    public BankAccount getAccount(long accountId) {
        BankAccount account = accounts.get(accountId);
        if (account == null) {
            throw new AccountNotFoundException(accountId);
        }
        return account;
    }

    public List<BankAccount> getAllAccounts() {
        return accounts.values().stream()
                .sorted(Comparator.comparingLong(BankAccount::getId))
                .collect(Collectors.toList());
    }

    public List<Long> getAccountIds() {
        return accounts.keySet().stream()
                .sorted()
                .collect(Collectors.toList());
    }

    public int getAccountCount() {
        return accounts.size();
    }

    public BigDecimal deposit(long accountId, BigDecimal amount) {
        BigDecimal normalized = BankAccount.normalizePositive(amount);
        Lock readLock = auditLock.readLock();
        readLock.lock();
        try {
            BankAccount account = getAccount(accountId);
            BigDecimal newBalance;
            Lock accountLock = account.getLock();
            accountLock.lock();
            try {
                newBalance = account.depositLocked(normalized);
            } finally {
                accountLock.unlock();
            }

            transactionLog.record(
                    TransactionType.DEPOSIT,
                    null,
                    accountId,
                    normalized,
                    TransactionStatus.SUCCESS,
                    "Новый баланс: " + newBalance.toPlainString()
            );
            return newBalance;
        } finally {
            readLock.unlock();
        }
    }

    public BigDecimal withdraw(long accountId, BigDecimal amount) {
        BigDecimal normalized = BankAccount.normalizePositive(amount);
        Lock readLock = auditLock.readLock();
        readLock.lock();
        try {
            BankAccount account = getAccount(accountId);
            BigDecimal newBalance;
            InsufficientFundsException failure = null;

            Lock accountLock = account.getLock();
            accountLock.lock();
            try {
                newBalance = account.withdrawLocked(normalized);
            } catch (InsufficientFundsException ex) {
                failure = ex;
                newBalance = null;
            } finally {
                accountLock.unlock();
            }

            if (failure != null) {
                transactionLog.record(
                        TransactionType.WITHDRAW,
                        accountId,
                        null,
                        normalized,
                        TransactionStatus.FAILED,
                        "Недостаточно средств (баланс: " + failure.getCurrentBalance().toPlainString() + ")"
                );
                throw failure;
            }

            transactionLog.record(
                    TransactionType.WITHDRAW,
                    accountId,
                    null,
                    normalized,
                    TransactionStatus.SUCCESS,
                    "Новый баланс: " + newBalance.toPlainString()
            );
            return newBalance;
        } finally {
            readLock.unlock();
        }
    }

    public void transfer(long fromAccountId, long toAccountId, BigDecimal amount) {
        if (fromAccountId == toAccountId) {
            throw new InvalidAmountException("Нельзя выполнить перевод на тот же самый счёт #" + fromAccountId);
        }
        BigDecimal normalized = BankAccount.normalizePositive(amount);

        Lock readLock = auditLock.readLock();
        readLock.lock();
        try {
            BankAccount from = getAccount(fromAccountId);
            BankAccount to = getAccount(toAccountId);

            // Упорядочение ресурсов по ID гарантирует отсутствие deadlock
            BankAccount firstLockAccount = from.getId() < to.getId() ? from : to;
            BankAccount secondLockAccount = from.getId() < to.getId() ? to : from;

            BigDecimal newFromBalance = null;
            BigDecimal newToBalance = null;
            InsufficientFundsException failure = null;

            Lock firstLock = firstLockAccount.getLock();
            Lock secondLock = secondLockAccount.getLock();

            firstLock.lock();
            try {
                secondLock.lock();
                try {
                    if (from.getBalanceLocked().compareTo(normalized) < 0) {
                        failure = new InsufficientFundsException(
                                fromAccountId,
                                from.getBalanceLocked(),
                                normalized
                        );
                    } else {
                        newFromBalance = from.withdrawLocked(normalized);
                        newToBalance = to.depositLocked(normalized);
                    }
                } finally {
                    secondLock.unlock();
                }
            } finally {
                firstLock.unlock();
            }

            if (failure != null) {
                transactionLog.record(
                        TransactionType.TRANSFER,
                        fromAccountId,
                        toAccountId,
                        normalized,
                        TransactionStatus.FAILED,
                        "Недостаточно средств на #" + fromAccountId
                                + " (баланс: " + failure.getCurrentBalance().toPlainString() + ")"
                );
                throw failure;
            }

            transactionLog.record(
                    TransactionType.TRANSFER,
                    fromAccountId,
                    toAccountId,
                    normalized,
                    TransactionStatus.SUCCESS,
                    String.format(
                            "Балансы: #%d=%s, #%d=%s",
                            fromAccountId, newFromBalance.toPlainString(),
                            toAccountId, newToBalance.toPlainString()
                    )
            );
        } finally {
            readLock.unlock();
        }
    }

    public boolean tryTransfer(long fromAccountId, long toAccountId, BigDecimal amount) {
        try {
            transfer(fromAccountId, toAccountId, amount);
            return true;
        } catch (InsufficientFundsException ex) {
            return false;
        }
    }

    public BigDecimal getTotalBalance() {
        return takeAuditSnapshot().getTotalBalance();
    }

    public AuditSnapshot takeAuditSnapshot() {
        Lock writeLock = auditLock.writeLock();
        writeLock.lock();
        try {
            BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
            int negativeCount = 0;
            Map<Long, BigDecimal> balances = new HashMap<>();

            for (BankAccount account : accounts.values()) {
                BigDecimal bal = account.getBalance();
                balances.put(account.getId(), bal);
                total = total.add(bal);
                if (bal.compareTo(BigDecimal.ZERO) < 0) {
                    negativeCount++;
                }
            }

            return new AuditSnapshot(total, accounts.size(), negativeCount, transactionLog.size(), balances);
        } finally {
            writeLock.unlock();
        }
    }

    public boolean verifyLedgerIntegrity() {
        Lock writeLock = auditLock.writeLock();
        writeLock.lock();
        try {
            Map<Long, BigDecimal> replayed = new HashMap<>();
            for (Long id : accounts.keySet()) {
                replayed.put(id, BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
            }

            for (Transaction tx : transactionLog.getAll()) {
                if (tx.getStatus() != TransactionStatus.SUCCESS) {
                    continue;
                }
                BigDecimal amount = tx.getAmount();
                switch (tx.getType()) {
                    case ACCOUNT_CREATED:
                    case DEPOSIT:
                        replayed.merge(tx.getToAccountId(), amount, BigDecimal::add);
                        break;
                    case WITHDRAW:
                        replayed.merge(tx.getFromAccountId(), amount.negate(), BigDecimal::add);
                        break;
                    case TRANSFER:
                        replayed.merge(tx.getFromAccountId(), amount.negate(), BigDecimal::add);
                        replayed.merge(tx.getToAccountId(), amount, BigDecimal::add);
                        break;
                    default:
                        throw new IllegalStateException("Неизвестный тип транзакции: " + tx.getType());
                }
            }

            for (BankAccount account : accounts.values()) {
                BigDecimal actual = account.getBalance();
                BigDecimal expected = replayed.getOrDefault(
                        account.getId(),
                        BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY)
                );
                if (actual.compareTo(expected) != 0) {
                    return false;
                }
            }
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public static final class AuditSnapshot {
        private final BigDecimal totalBalance;
        private final int accountCount;
        private final int negativeBalanceCount;
        private final int transactionCount;
        private final Map<Long, BigDecimal> accountBalances;

        public AuditSnapshot(
                BigDecimal totalBalance,
                int accountCount,
                int negativeBalanceCount,
                int transactionCount,
                Map<Long, BigDecimal> accountBalances
        ) {
            this.totalBalance = totalBalance;
            this.accountCount = accountCount;
            this.negativeBalanceCount = negativeBalanceCount;
            this.transactionCount = transactionCount;
            this.accountBalances = accountBalances;
        }

        public BigDecimal getTotalBalance() {
            return totalBalance;
        }

        public int getAccountCount() {
            return accountCount;
        }

        public int getNegativeBalanceCount() {
            return negativeBalanceCount;
        }

        public int getTransactionCount() {
            return transactionCount;
        }

        public Map<Long, BigDecimal> getAccountBalances() {
            return accountBalances;
        }
    }
}
