package bank;

import bank.exception.InsufficientFundsException;
import bank.exception.InvalidAmountException;
import bank.log.TransactionLog;
import bank.model.BankAccount;
import bank.model.Transaction;
import bank.service.Bank;
import bank.simulation.SimulationResult;
import bank.simulation.TransferSimulator;

import java.math.BigDecimal;
import java.util.List;


public class Main {
    public static void main(String[] args) throws Exception {
        Bank bank = new Bank("Многопоточный Банк (Вариант 3)");
        runDemonstration(bank);
    }

    private static void runDemonstration(Bank bank) throws Exception {
        printBanner("ЛАБОРАТОРНАЯ РАБОТА: БАНКОВСКАЯ СИСТЕМА (ВАРИАНТ 3)");

        printSection("1. Создание банковских счетов с начальным балансом");
        BankAccount alice = bank.createAccount("Иванова Алиса", new BigDecimal("5000.00"));
        BankAccount bob = bank.createAccount("Петров Борис", new BigDecimal("3500.00"));
        BankAccount carol = bank.createAccount("Сидорова Карина", new BigDecimal("1500.00"));

        System.out.println("Созданы счета:");
        System.out.println("  " + alice);
        System.out.println("  " + bob);
        System.out.println("  " + carol);


        try {
            bank.createAccount("Нарушитель", new BigDecimal("-100.00"));
        } catch (InvalidAmountException ex) {
            System.out.println("Проверка запрета отрицательного начального баланса: [ОК] " + ex.getMessage());
        }
        System.out.println("Общий баланс банка: " + bank.getTotalBalance().toPlainString());


        printSection("2. Пополнение, снятие и проверка запрета отрицательного баланса");
        BigDecimal aliceAfterDeposit = bank.deposit(alice.getId(), new BigDecimal("1250.50"));
        System.out.println("Пополнение счёта #" + alice.getId() + " на 1250.50 -> баланс: " + aliceAfterDeposit.toPlainString());

        BigDecimal bobAfterWithdraw = bank.withdraw(bob.getId(), new BigDecimal("500.00"));
        System.out.println("Снятие со счёта #" + bob.getId() + " суммы 500.00 -> баланс: " + bobAfterWithdraw.toPlainString());

        try {
            bank.withdraw(carol.getId(), new BigDecimal("9999.00"));
        } catch (InsufficientFundsException ex) {
            System.out.println("Попытка уйти в минус при снятии: [ОТКЛОНЕНО] " + ex.getMessage());
        }
        System.out.println("Баланс счёта #" + carol.getId() + " после отклонённого снятия: " + carol.getBalance().toPlainString());


        printSection("3. Перевод средств между счетами");
        BigDecimal totalBeforeSingleTransfers = bank.getTotalBalance();
        bank.transfer(alice.getId(), carol.getId(), new BigDecimal("750.50"));
        System.out.printf("Перевод 750.50 со счёта #%d на счёт #%d выполнен -> #%d=%s, #%d=%s%n",
                alice.getId(), carol.getId(),
                alice.getId(), alice.getBalance().toPlainString(),
                carol.getId(), carol.getBalance().toPlainString());

        try {
            bank.transfer(carol.getId(), bob.getId(), new BigDecimal("50000.00"));
        } catch (InsufficientFundsException ex) {
            System.out.println("Попытка перевода сверх баланса: [ОТКЛОНЕНО] " + ex.getMessage());
        }
        BigDecimal totalAfterSingleTransfers = bank.getTotalBalance();
        System.out.printf("Общая сумма ДО переводов: %s | ПОСЛЕ: %s | Сохранена: %s%n",
                totalBeforeSingleTransfers.toPlainString(),
                totalAfterSingleTransfers.toPlainString(),
                totalBeforeSingleTransfers.compareTo(totalAfterSingleTransfers) == 0 ? "ДА" : "НЕТ");


        printSection("4. Многопоточное выполнение 10 000 случайных переводов");
        for (int i = 4; i <= 20; i++) {
            BigDecimal startBal = BigDecimal.valueOf(500L + (i * 250L)).setScale(2);
            bank.createAccount("Клиент-" + i, startBal);
        }

        int threadCount = 16;
        int transferCount = 10_000;
        int maxTransferCents = 40_000;

        System.out.printf("Всего счетов: %d | Рабочих потоков: %d | Случайных переводов: %d%n",
                bank.getAccountCount(), threadCount, transferCount);
        System.out.println("Запуск симуляции с параллельным потоком-аудитором...");

        TransferSimulator simulator = new TransferSimulator(bank);
        SimulationResult result = simulator.runRandomTransfers(threadCount, transferCount, maxTransferCents);

        printSection("5. Результаты симуляции и проверка инвариантов");
        System.out.printf("Всего попыток переводов:         %d%n", result.getTotalTransfersAttempted());
        System.out.printf("  - успешных переводов:          %d%n", result.getSuccessfulTransfers());
        System.out.printf("  - отклонено (нехватка средств):%d%n", result.getRejectedTransfers());
        System.out.printf("Общий баланс ДО симуляции:       %s%n", result.getInitialTotalBalance().toPlainString());
        System.out.printf("Общий баланс ПОСЛЕ симуляции:    %s%n", result.getFinalTotalBalance().toPlainString());
        System.out.printf("Сохранение общей суммы:          %s%n", result.isTotalBalancePreserved() ? "[ОК]" : "[ОШИБКА]");
        System.out.printf("Счетов с отрицательным балансом: %d %s%n",
                result.getNegativeBalanceAccounts(),
                result.getNegativeBalanceAccounts() == 0 ? "[ОК]" : "[ОШИБКА]");
        System.out.printf("Аудит во время переводов:        %d проверок, аномалий: %d %s%n",
                result.getLiveAuditChecksPerformed(),
                result.getLiveAuditAnomalies(),
                result.getLiveAuditAnomalies() == 0 ? "[ОК]" : "[ОШИБКА]");
        System.out.printf("Полная сверка балансов с логом:  %s%n",
                result.isLedgerConsistent() ? "[ОК]" : "[ОШИБКА]");

        if (!result.isAllInvariantsSatisfied()) {
            throw new IllegalStateException("Нарушен один или несколько инвариантов банковской системы!");
        }


        System.out.println();
        System.out.println("Итоговые балансы счетов (первые 10 из " + bank.getAccountCount() + "):");
        List<BankAccount> accounts = bank.getAllAccounts();
        for (int i = 0; i < Math.min(10, accounts.size()); i++) {
            BankAccount acc = accounts.get(i);
            System.out.printf("  #%-2d | %-18s | %12s%n",
                    acc.getId(), acc.getOwner(), acc.getBalance().toPlainString());
        }


        printSection("6. Журнал транзакций");
        TransactionLog log = bank.getTransactionLog();
        System.out.println("Всего записей в журнале: " + log.size());
        System.out.println();
        System.out.println("Последние 10 записей журнала:");
        for (Transaction tx : log.getLast(10)) {
            System.out.println("  " + tx);
        }
    }

    private static void printBanner(String title) {
        System.out.println("================================================================================");
        System.out.println("  " + title);
        System.out.println("================================================================================");
    }

    private static void printSection(String title) {
        System.out.println();
        System.out.println("--- " + title + " ---");
    }
}
