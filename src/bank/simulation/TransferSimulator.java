package bank.simulation;

import bank.service.Bank;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class TransferSimulator {
    private final Bank bank;

    public TransferSimulator(Bank bank) {
        this.bank = bank;
    }

    public SimulationResult runRandomTransfers(int threadCount, int totalTransfers, int maxAmountCents)
            throws InterruptedException, ExecutionException {
        if (threadCount <= 0) {
            throw new IllegalArgumentException("Количество потоков должно быть положительным");
        }
        if (totalTransfers <= 0) {
            throw new IllegalArgumentException("Количество переводов должно быть положительным");
        }
        if (maxAmountCents <= 0) {
            throw new IllegalArgumentException("Максимальная сумма перевода должна быть положительной");
        }

        List<Long> accountIds = bank.getAccountIds();
        if (accountIds.size() < 2) {
            throw new IllegalStateException("Для моделирования переводов требуется минимум 2 счёта");
        }

        final BigDecimal initialTotal = bank.getTotalBalance();
        final AtomicBoolean running = new AtomicBoolean(true);
        final AtomicInteger liveAuditChecks = new AtomicInteger(0);
        final AtomicInteger liveAuditAnomalies = new AtomicInteger(0);

        // Фоновый аудитор проверяет инварианты банка во время переводов
        Thread auditorThread = new Thread(() -> {
            while (running.get()) {
                Bank.AuditSnapshot snapshot = bank.takeAuditSnapshot();
                liveAuditChecks.incrementAndGet();
                if (snapshot.getTotalBalance().compareTo(initialTotal) != 0
                        || snapshot.getNegativeBalanceCount() > 0) {
                    liveAuditAnomalies.incrementAndGet();
                }
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "Bank-Auditor");
        auditorThread.setDaemon(true);

        AtomicInteger workerIndex = new AtomicInteger(1);
        ThreadFactory namedFactory = r -> new Thread(r, "TransferWorker-" + workerIndex.getAndIncrement());

        ExecutorService executor = Executors.newFixedThreadPool(threadCount, namedFactory);

        int basePerThread = totalTransfers / threadCount;
        int remainder = totalTransfers % threadCount;

        List<Future<WorkerStats>> futures = new ArrayList<>(threadCount);

        try {
            auditorThread.start();

            for (int i = 0; i < threadCount; i++) {
                final int transfersForThisWorker = basePerThread + (i < remainder ? 1 : 0);
                Callable<WorkerStats> task = () -> {
                    int success = 0;
                    int rejected = 0;
                    int accountCount = accountIds.size();
                    ThreadLocalRandom random = ThreadLocalRandom.current();

                    for (int k = 0; k < transfersForThisWorker; k++) {
                        int fromIdx = random.nextInt(accountCount);
                        int toIdx = random.nextInt(accountCount - 1);
                        if (toIdx >= fromIdx) {
                            toIdx++;
                        }
                        long fromId = accountIds.get(fromIdx);
                        long toId = accountIds.get(toIdx);

                        int cents = random.nextInt(1, maxAmountCents + 1);
                        BigDecimal amount = BigDecimal.valueOf(cents, 2);

                        if (bank.tryTransfer(fromId, toId, amount)) {
                            success++;
                        } else {
                            rejected++;
                        }
                    }
                    return new WorkerStats(success, rejected);
                };
                futures.add(executor.submit(task));
            }

            int totalSuccess = 0;
            int totalRejected = 0;
            for (Future<WorkerStats> future : futures) {
                WorkerStats stats = future.get();
                totalSuccess += stats.successful;
                totalRejected += stats.rejected;
            }

            running.set(false);
            auditorThread.join(1000);

            Bank.AuditSnapshot finalSnapshot = bank.takeAuditSnapshot();
            boolean ledgerConsistent = bank.verifyLedgerIntegrity();

            return new SimulationResult(
                    threadCount,
                    totalSuccess + totalRejected,
                    totalSuccess,
                    totalRejected,
                    initialTotal,
                    finalSnapshot.getTotalBalance(),
                    finalSnapshot.getNegativeBalanceCount(),
                    liveAuditChecks.get(),
                    liveAuditAnomalies.get(),
                    ledgerConsistent
            );
        } finally {
            running.set(false);
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private static final class WorkerStats {
        private final int successful;
        private final int rejected;

        private WorkerStats(int successful, int rejected) {
            this.successful = successful;
            this.rejected = rejected;
        }
    }
}
