package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.ReportData;
import com.budgetly.model.TxnKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ReportServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);
    private static final LocalDate NOV_1 = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);

    private ReportService reports;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        DatabaseManager db = TestSupport.newDb(dir);
        TxnService txns = new TxnService(db);
        LedgerService ledger = new LedgerService(db);
        ReservedExpenseService reserved = new ReservedExpenseService(db);
        new BalanceService(db).setOpeningBalance(100_000);
        reports = new ReportService(db);

        long salary = TestSupport.category(db, "Salary", TxnKind.INCOME);
        long food = TestSupport.category(db, "Food & Dining", TxnKind.EXPENSE);

        txns.add(TxnKind.EXPENSE, 40_000, food, null, LocalDate.of(2026, 10, 20), "before the range");
        txns.add(TxnKind.INCOME, 500_000, salary, null, LocalDate.of(2026, 11, 1), "November pay");
        txns.add(TxnKind.EXPENSE, 120_000, food, null, LocalDate.of(2026, 11, 10), "Dinner");
        txns.add(TxnKind.EXPENSE, 9_999, food, null, LocalDate.of(2026, 12, 2), "after the range");

        LedgerEntry iOwe = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 50_000, NOV_1, null, null);
        ledger.recordSettlement(iOwe.id(), 50_000, LocalDate.of(2026, 11, 15), null);
        LedgerEntry theyOwe = ledger.createEntry(LedgerDirection.RECEIVABLE, "Asha", 30_000, NOV_1, null, null);
        ledger.recordSettlement(theyOwe.id(), 30_000, LocalDate.of(2026, 11, 20), null);
        ledger.createEntry(LedgerDirection.PAYABLE, "Meera", 25_000, NOV_1, null, null);   // still outstanding
        reserved.reserve("Trip", 10_000, null, null, null);
    }

    @Test
    void totalsAndBalancesForTheRange() {
        ReportData d = reports.build(NOV_1, NOV_30, TODAY);

        assertEquals(60_000, d.openingBalanceMinor());          // 100k opening - 40k spent in October
        assertEquals(500_000, d.incomeMinor());
        assertEquals(120_000, d.expenseMinor());
        assertEquals(50_000, d.debtRepaidMinor());
        assertEquals(30_000, d.debtCollectedMinor());
        assertEquals(420_000, d.closingBalanceMinor());
    }

    @Test
    void balanceIdentityHolds() {
        ReportData d = reports.build(NOV_1, NOV_30, TODAY);
        assertEquals(d.closingBalanceMinor(),
                d.openingBalanceMinor() + d.incomeMinor() - d.expenseMinor() + d.debtCollectedMinor() - d.debtRepaidMinor());
    }

    @Test
    void rowsAreOldestFirstWithDebtMovementsFlagged() {
        ReportData d = reports.build(NOV_1, NOV_30, TODAY);

        assertEquals(4, d.rows().size());                       // pay, dinner, repayment, collection
        for (int i = 1; i < d.rows().size(); i++) {
            assertFalse(d.rows().get(i).date().isBefore(d.rows().get(i - 1).date()));
        }
        assertEquals(2, d.rows().stream().filter(ReportData.Row::debtMovement).count());
        assertEquals(500_000, d.rows().get(0).signedMinor());
        assertEquals(-120_000, d.rows().get(1).signedMinor());
    }

    @Test
    void categoryBreakdownExcludesDebtMovements() {
        ReportData d = reports.build(NOV_1, NOV_30, TODAY);
        assertEquals(1, d.expenseByCategory().size());
        assertEquals("Food & Dining", d.expenseByCategory().get(0).categoryName());
        assertEquals(120_000, d.expenseByCategory().get(0).totalMinor());
        assertEquals(1, d.incomeByCategory().size());
    }

    @Test
    void positionSnapshotShowsOutstandingAmounts() {
        ReportData d = reports.build(NOV_1, NOV_30, TODAY);
        assertEquals(25_000, d.payablesMinor());
        assertEquals(0, d.receivablesMinor());
        assertEquals(10_000, d.reservedMinor());
    }

    @Test
    void emptyRangeStillProducesAValidReport() {
        ReportData d = reports.build(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31), TODAY);
        assertEquals(0, d.rows().size());
        assertEquals(100_000, d.openingBalanceMinor());
        assertEquals(100_000, d.closingBalanceMinor());
    }

    @Test
    void rejectsBadRanges() {
        assertThrows(IllegalArgumentException.class, () -> reports.build(NOV_30, NOV_1, TODAY));
        assertThrows(IllegalArgumentException.class, () -> reports.build(null, NOV_1, TODAY));
    }
}
