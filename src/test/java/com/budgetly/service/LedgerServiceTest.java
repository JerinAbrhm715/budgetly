package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.LedgerStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class LedgerServiceTest {

    private static final LocalDate D = LocalDate.of(2026, 11, 15);

    private LedgerService ledger;
    private BalanceService balance;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        DatabaseManager db = TestSupport.newDb(dir);
        ledger = new LedgerService(db);
        balance = new BalanceService(db);
    }

    @Test
    void partialThenFullSettlementMovesThroughStatuses() {
        LedgerEntry e = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 100_000, D, null, "loan");
        assertEquals(LedgerStatus.OPEN, e.status());

        LedgerEntry afterPartial = ledger.recordSettlement(e.id(), 40_000, D, null);
        assertEquals(LedgerStatus.PARTIAL, afterPartial.status());
        assertEquals(60_000, afterPartial.remainingMinor());

        LedgerEntry afterFull = ledger.recordSettlement(e.id(), 60_000, D, null);
        assertEquals(LedgerStatus.SETTLED, afterFull.status());
        assertEquals(0, afterFull.remainingMinor());
    }

    @Test
    void overPaymentAndSettledEntriesAreRejected() {
        LedgerEntry e = ledger.createEntry(LedgerDirection.RECEIVABLE, "Asha", 50_000, D, null, null);
        assertThrows(IllegalArgumentException.class, () -> ledger.recordSettlement(e.id(), 50_001, D, null));

        ledger.recordSettlement(e.id(), 50_000, D, null);
        assertThrows(IllegalStateException.class, () -> ledger.recordSettlement(e.id(), 1, D, null));
    }

    @Test
    void repayingADebtLowersTotalBalanceAndCollectingRaisesIt() {
        balance.setOpeningBalance(1_000_000);

        LedgerEntry iOwe = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 300_000, D, null, null);
        ledger.recordSettlement(iOwe.id(), 100_000, D, null);
        assertEquals(900_000, balance.summary().totalBalanceMinor());

        LedgerEntry theyOwe = ledger.createEntry(LedgerDirection.RECEIVABLE, "Asha", 200_000, D, null, null);
        ledger.recordSettlement(theyOwe.id(), 200_000, D, null);
        assertEquals(1_100_000, balance.summary().totalBalanceMinor());
    }

    @Test
    void deletingASettlementRestoresEverything() {
        balance.setOpeningBalance(1_000_000);
        LedgerEntry e = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 300_000, D, null, null);
        ledger.recordSettlement(e.id(), 100_000, D, null);

        long settlementId = ledger.settlements(e.id()).get(0).id();
        LedgerEntry restored = ledger.deleteSettlement(settlementId);

        assertEquals(LedgerStatus.OPEN, restored.status());
        assertEquals(300_000, restored.remainingMinor());
        assertEquals(1_000_000, balance.summary().totalBalanceMinor());
    }

    @Test
    void overdueEntriesAreDetected() {
        ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 10_000, D, D.plusDays(5), null);
        ledger.createEntry(LedgerDirection.PAYABLE, "Asha", 10_000, D, D.plusDays(30), null);

        var overdue = ledger.overdue(D.plusDays(10));
        assertEquals(1, overdue.size());
        assertEquals("Ravi", overdue.get(0).personName());
    }

    @Test
    void sameNameIsTheSamePersonRegardlessOfCase() {
        LedgerEntry a = ledger.createEntry(LedgerDirection.PAYABLE, "Ravi", 10_000, D, null, null);
        LedgerEntry b = ledger.createEntry(LedgerDirection.PAYABLE, "ravi", 20_000, D, null, null);
        assertEquals(a.personId(), b.personId());
    }
}
