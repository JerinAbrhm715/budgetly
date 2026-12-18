package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.MonthComparison;
import com.budgetly.model.MonthSummary;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalyticsServiceTest {

    private static final YearMonth OCT = YearMonth.of(2026, 10);
    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final YearMonth DEC = YearMonth.of(2026, 12);   // "today's" month in these tests

    private DatabaseManager db;
    private TxnService txns;
    private LedgerService ledger;
    private BalanceService balance;
    private ArchiveService archive;
    private AnalyticsService analytics;
    private long salary, food, groceries;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        db = TestSupport.newDb(dir);
        txns = new TxnService(db);
        ledger = new LedgerService(db);
        balance = new BalanceService(db);
        archive = new ArchiveService(db);
        analytics = new AnalyticsService(db, archive);
        salary = TestSupport.category(db, "Salary", TxnKind.INCOME);
        food = TestSupport.category(db, "Food & Dining", TxnKind.EXPENSE);
        groceries = TestSupport.category(db, "Groceries", TxnKind.EXPENSE);

        balance.setOpeningBalance(100_000);
        txns.add(TxnKind.INCOME, 500_000, salary, null, LocalDate.of(2026, 10, 1), null);
        txns.add(TxnKind.EXPENSE, 120_000, food, null, LocalDate.of(2026, 10, 10), null);
        txns.add(TxnKind.EXPENSE, 80_000, groceries, null, LocalDate.of(2026, 10, 12), null);
        txns.add(TxnKind.INCOME, 500_000, salary, null, LocalDate.of(2026, 11, 1), null);
        txns.add(TxnKind.EXPENSE, 180_000, food, null, LocalDate.of(2026, 11, 9), null);
    }

    @Test
    void archivesEveryCompletedMonthWithCarriedBalances() {
        assertEquals(2, archive.archiveCompletedMonths(DEC));     // Oct + Nov
        assertEquals(0, archive.archiveCompletedMonths(DEC));     // nothing left to do

        MonthSummary oct = analytics.month(OCT, DEC);
        assertTrue(oct.fromArchive());
        assertEquals(500_000, oct.incomeMinor());
        assertEquals(200_000, oct.expenseMinor());
        assertEquals(300_000, oct.netSavingsMinor());
        assertEquals(400_000, oct.closingBalanceMinor());          // 100k opening + 500k - 200k

        MonthSummary nov = analytics.month(NOV, DEC);
        assertEquals(720_000, nov.closingBalanceMinor());          // 400k + 500k - 180k
        assertEquals(1, nov.expenseCategories().size());
    }

    @Test
    void currentMonthIsAlwaysLive() {
        txns.add(TxnKind.EXPENSE, 7_000, food, null, LocalDate.of(2026, 12, 2), null);
        MonthSummary dec = analytics.month(DEC, DEC);
        assertFalse(dec.fromArchive());
        assertEquals(7_000, dec.expenseMinor());
        assertEquals(713_000, dec.closingBalanceMinor());
    }

    @Test
    void editingAPastMonthInvalidatesThatAndLaterArchivesThenRebuildsThem() {
        archive.archiveCompletedMonths(DEC);
        assertEquals(400_000, analytics.month(OCT, DEC).closingBalanceMinor());

        txns.add(TxnKind.EXPENSE, 50_000, food, null, LocalDate.of(2026, 10, 20), null);   // trigger fires

        assertEquals(2, archive.archiveCompletedMonths(DEC));      // both months were dropped, both rebuilt
        assertEquals(350_000, analytics.month(OCT, DEC).closingBalanceMinor());
        assertEquals(670_000, analytics.month(NOV, DEC).closingBalanceMinor());   // change cascaded forward
    }

    @Test
    void editingNovemberLeavesOctoberArchiveAlone() {
        archive.archiveCompletedMonths(DEC);
        txns.add(TxnKind.EXPENSE, 10_000, food, null, LocalDate.of(2026, 11, 20), null);
        assertEquals(1, archive.archiveCompletedMonths(DEC));      // only November rebuilt
    }

    @Test
    void changingTheOpeningBalanceInvalidatesEverything() {
        archive.archiveCompletedMonths(DEC);
        balance.setOpeningBalance(0);
        assertEquals(2, archive.archiveCompletedMonths(DEC));
        assertEquals(300_000, analytics.month(OCT, DEC).closingBalanceMinor());
    }

    @Test
    void debtMovementsAffectBalanceButNotIncomeOrSpending() {
        LedgerEntry debt = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 50_000, LocalDate.of(2026, 10, 2), null, null);
        ledger.recordSettlement(debt.id(), 50_000, LocalDate.of(2026, 10, 15), null);

        MonthSummary oct = analytics.month(OCT, DEC);
        assertEquals(200_000, oct.expenseMinor());                 // repayment not counted as spending
        assertEquals(350_000, oct.closingBalanceMinor());          // but the cash really left
    }

    @Test
    void comparesTwoMonthsWithVariance() {
        MonthComparison c = analytics.compare(OCT, NOV, DEC);

        assertEquals(200_000, c.a().expenseMinor());
        assertEquals(180_000, c.b().expenseMinor());
        assertEquals(-10.0, c.expenseChangePct().doubleValue());                 // spending fell 10%
        assertEquals(0.0, c.incomeChangePct().doubleValue());
        assertEquals(320_000, c.b().netSavingsMinor());
        assertEquals(6.666, c.netChangePct().doubleValue(), 0.01);               // 300k -> 320k

        var foodRow = c.rows().stream().filter(r -> r.categoryName().equals("Food & Dining")).findFirst().orElseThrow();
        assertEquals(120_000, foodRow.aMinor());
        assertEquals(180_000, foodRow.bMinor());
        assertEquals(50.0, foodRow.variancePct().doubleValue());

        var groceriesRow = c.rows().stream().filter(r -> r.categoryName().equals("Groceries")).findFirst().orElseThrow();
        assertEquals(-100.0, groceriesRow.variancePct().doubleValue());          // spent 80k then nothing
    }

    @Test
    void variancePctHandlesZeroBaselines() {
        assertNull(MonthComparison.variancePct(0, 500));
        assertEquals(0.0, MonthComparison.variancePct(0, 0).doubleValue());
        assertEquals(100.0, MonthComparison.variancePct(-50, 0).doubleValue());  // a loss shrinking to zero improves by 100%
    }

    @Test
    void trendReturnsOldestFirstIncludingEmptyMonths() {
        List<MonthSummary> t = analytics.trend(DEC, 4);            // Sep, Oct, Nov, Dec
        assertEquals(4, t.size());
        assertEquals(YearMonth.of(2026, 9), t.get(0).month());
        assertEquals(0, t.get(0).incomeMinor());
        assertEquals(100_000, t.get(0).closingBalanceMinor());     // before any transaction: just the opening balance
        assertEquals(DEC, t.get(3).month());
    }
}
