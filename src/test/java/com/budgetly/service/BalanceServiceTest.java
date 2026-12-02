package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.BalanceSummary;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.ReservedExpense;
import com.budgetly.model.TxnKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class BalanceServiceTest {

    private static final LocalDate D = LocalDate.of(2026, 11, 15);

    private DatabaseManager db;
    private TxnService txns;
    private LedgerService ledger;
    private ReservedExpenseService reserved;
    private BalanceService balance;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        db = TestSupport.newDb(dir);
        txns = new TxnService(db);
        ledger = new LedgerService(db);
        reserved = new ReservedExpenseService(db);
        balance = new BalanceService(db);
    }

    @Test
    void emptyDatabaseHasZeroBalance() {
        BalanceSummary s = balance.summary();
        assertEquals(0, s.totalBalanceMinor());
        assertEquals(0, s.safeToSpendMinor());
    }

    @Test
    void reservingLocksMoneyButDoesNotChangeTotalBalance() {
        balance.setOpeningBalance(1_000_000);
        txns.add(TxnKind.INCOME, 500_000, TestSupport.category(db, "Salary", TxnKind.INCOME), null, D, null);

        reserved.reserve("Goa trip", 200_000, D.plusDays(30), null, null);

        BalanceSummary s = balance.summary();
        assertEquals(1_500_000, s.totalBalanceMinor());
        assertEquals(200_000, s.reservedMinor());
        assertEquals(1_300_000, s.safeToSpendMinor());
    }

    @Test
    void payablesReduceSafeToSpendButNotTotal() {
        balance.setOpeningBalance(1_000_000);
        ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 300_000, D, null, null);

        BalanceSummary s = balance.summary();
        assertEquals(1_000_000, s.totalBalanceMinor());
        assertEquals(700_000, s.safeToSpendMinor());
    }

    @Test
    void receivablesAreNotCountedAsSafeMoneyUntilCollected() {
        balance.setOpeningBalance(1_000_000);
        LedgerEntry owed = ledger.createEntry(LedgerDirection.RECEIVABLE, "Asha", 400_000, D, null, null);

        assertEquals(1_000_000, balance.summary().safeToSpendMinor());
        assertEquals(400_000, balance.summary().receivablesMinor());

        ledger.recordSettlement(owed.id(), 400_000, D, null);
        assertEquals(1_400_000, balance.summary().safeToSpendMinor());
    }

    @Test
    void safeToSpendStaysStableWhenYouFulfilPlansAndRepayDebts() {
        balance.setOpeningBalance(1_000_000);
        ReservedExpense trip = reserved.reserve("Trip", 200_000, D, null, null);
        LedgerEntry debt = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 300_000, D, null, null);
        long before = balance.summary().safeToSpendMinor();           // 1,000,000 - 200,000 - 300,000
        assertEquals(500_000, before);

        ledger.recordSettlement(debt.id(), 300_000, D, null);         // money was already "set aside"
        assertEquals(before, balance.summary().safeToSpendMinor());

        reserved.markSpent(trip.id(), D, null, null);                 // reservation becomes a real expense
        BalanceSummary after = balance.summary();
        assertEquals(500_000, after.totalBalanceMinor());
        assertEquals(0, after.reservedMinor());
        assertEquals(before, after.safeToSpendMinor());               // no double counting
    }

    @Test
    void debtMovementsAreExcludedFromSpendingTotals() {
        txns.add(TxnKind.EXPENSE, 50_000, TestSupport.category(db, "Groceries", TxnKind.EXPENSE), null, D, null);
        LedgerEntry debt = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 100_000, D, null, null);
        ledger.recordSettlement(debt.id(), 100_000, D, null);

        assertEquals(50_000, txns.total(TxnKind.EXPENSE, null, null));          // real spending only
        assertEquals(-150_000, balance.summary().totalBalanceMinor());          // but cash fell by both
    }
}
