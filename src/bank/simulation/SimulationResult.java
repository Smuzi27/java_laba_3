package bank.simulation;

import java.math.BigDecimal;


public final class SimulationResult {
    private final int threadCount;
    private final int totalTransfersAttempted;
    private final int successfulTransfers;
    private final int rejectedTransfers;
    private final BigDecimal initialTotalBalance;
    private final BigDecimal finalTotalBalance;
    private final int negativeBalanceAccounts;
    private final int liveAuditChecksPerformed;
    private final int liveAuditAnomalies;
    private final boolean ledgerConsistent;

    public SimulationResult(
            int threadCount,
            int totalTransfersAttempted,
            int successfulTransfers,
            int rejectedTransfers,
            BigDecimal initialTotalBalance,
            BigDecimal finalTotalBalance,
            int negativeBalanceAccounts,
            int liveAuditChecksPerformed,
            int liveAuditAnomalies,
            boolean ledgerConsistent
    ) {
        this.threadCount = threadCount;
        this.totalTransfersAttempted = totalTransfersAttempted;
        this.successfulTransfers = successfulTransfers;
        this.rejectedTransfers = rejectedTransfers;
        this.initialTotalBalance = initialTotalBalance;
        this.finalTotalBalance = finalTotalBalance;
        this.negativeBalanceAccounts = negativeBalanceAccounts;
        this.liveAuditChecksPerformed = liveAuditChecksPerformed;
        this.liveAuditAnomalies = liveAuditAnomalies;
        this.ledgerConsistent = ledgerConsistent;
    }

    public int getThreadCount() {
        return threadCount;
    }

    public int getTotalTransfersAttempted() {
        return totalTransfersAttempted;
    }

    public int getSuccessfulTransfers() {
        return successfulTransfers;
    }

    public int getRejectedTransfers() {
        return rejectedTransfers;
    }

    public BigDecimal getInitialTotalBalance() {
        return initialTotalBalance;
    }

    public BigDecimal getFinalTotalBalance() {
        return finalTotalBalance;
    }

    public int getNegativeBalanceAccounts() {
        return negativeBalanceAccounts;
    }

    public int getLiveAuditChecksPerformed() {
        return liveAuditChecksPerformed;
    }

    public int getLiveAuditAnomalies() {
        return liveAuditAnomalies;
    }

    public boolean isLedgerConsistent() {
        return ledgerConsistent;
    }

    public boolean isTotalBalancePreserved() {
        return initialTotalBalance.compareTo(finalTotalBalance) == 0;
    }

    public boolean isAllInvariantsSatisfied() {
        return isTotalBalancePreserved()
                && negativeBalanceAccounts == 0
                && liveAuditAnomalies == 0
                && ledgerConsistent;
    }
}
