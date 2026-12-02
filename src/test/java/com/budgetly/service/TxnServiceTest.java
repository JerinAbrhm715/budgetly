package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TxnServiceTest {

    private static final LocalDate D = LocalDate.of(2026, 11, 15);

    private DatabaseManager db;
    private TxnService txns;
    private long groceries;
    private long salary;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        db = TestSupport.newDb(dir);
        txns = new TxnService(db);
        groceries = TestSupport.category(db, "Groceries", TxnKind.EXPENSE);
        salary = TestSupport.category(db, "Salary", TxnKind.INCOME);
    }

    @Test
    void freshDatabaseIsMigratedAndSeeded() {
        assertEquals(2, db.schemaVersion());
        assertEquals(11, txns.categories(TxnKind.EXPENSE).size());   // system categories are hidden
        assertEquals(5, txns.categories(TxnKind.INCOME).size());
    }

    @Test
    void addsAndFindsTransactions() {
        Txn t = txns.add(TxnKind.EXPENSE, 12_550, groceries, null, D, "Milk and eggs");
        assertTrue(t.id() > 0);
        assertEquals(12_550, t.amountMinor());
        assertEquals(1, txns.search(TxnFilter.all()).size());
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> txns.add(TxnKind.EXPENSE, 0, groceries, null, D, null));
        assertThrows(IllegalArgumentException.class, () -> txns.add(TxnKind.EXPENSE, -5, groceries, null, D, null));
        // an EXPENSE cannot use an INCOME category
        assertThrows(IllegalArgumentException.class, () -> txns.add(TxnKind.EXPENSE, 100, salary, null, D, null));
    }

    @Test
    void systemCategoriesCannotBeUsedManually() {
        long repayment = TestSupport.category(db, "Debt Repayment", TxnKind.EXPENSE);
        assertThrows(IllegalArgumentException.class, () -> txns.add(TxnKind.EXPENSE, 100, repayment, null, D, null));
    }

    @Test
    void filtersByDateKindCategoryAndText() {
        txns.add(TxnKind.EXPENSE, 100, groceries, null, LocalDate.of(2026, 10, 5), "old shop");
        txns.add(TxnKind.EXPENSE, 200, groceries, null, LocalDate.of(2026, 11, 5), "vegetables");
        txns.add(TxnKind.INCOME, 900, salary, null, LocalDate.of(2026, 11, 1), "November pay");

        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);

        assertEquals(2, txns.search(new TxnFilter(from, to, null, null, null)).size());
        assertEquals(1, txns.search(new TxnFilter(from, to, TxnKind.EXPENSE, null, null)).size());
        assertEquals(1, txns.search(new TxnFilter(null, null, null, null, "vege")).size());
        assertEquals(2, txns.search(new TxnFilter(null, null, null, groceries, null)).size());
    }

    @Test
    void totalsPerCategory() {
        txns.add(TxnKind.EXPENSE, 100, groceries, null, D, null);
        txns.add(TxnKind.EXPENSE, 250, groceries, null, D, null);
        var totals = txns.totalsByCategory(TxnKind.EXPENSE, null, null);
        assertEquals(1, totals.size());
        assertEquals(350, totals.get(0).totalMinor());
    }

    @Test
    void updatesAndDeletes() {
        Txn t = txns.add(TxnKind.EXPENSE, 100, groceries, null, D, "x");
        Txn changed = txns.update(new Txn(t.id(), t.kind(), 999, t.categoryId(), null, D, "edited"));
        assertEquals(999, changed.amountMinor());

        txns.delete(t.id());
        assertEquals(List.of(), txns.search(TxnFilter.all()));
    }
}
