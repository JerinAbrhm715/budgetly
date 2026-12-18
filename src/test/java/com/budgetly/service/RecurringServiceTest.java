package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.Frequency;
import com.budgetly.model.RecurringRule;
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

class RecurringServiceTest {

    private DatabaseManager db;
    private RecurringService recurring;
    private TxnService txns;
    private long rent;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        db = TestSupport.newDb(dir);
        recurring = new RecurringService(db);
        txns = new TxnService(db);
        rent = TestSupport.category(db, "Rent & Housing", TxnKind.EXPENSE);
    }

    private List<LocalDate> generatedDates() {
        return txns.search(TxnFilter.all()).stream().map(Txn::date).sorted().toList();
    }

    @Test
    void monthlyRuleKeepsTheOriginalDayOfMonth() {
        recurring.add(TxnKind.EXPENSE, 500_000, rent, Frequency.MONTHLY, LocalDate.of(2026, 1, 31), null, "Rent");
        int created = recurring.generateDue(LocalDate.of(2026, 3, 31));

        assertEquals(3, created);
        assertEquals(List.of(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
                generatedDates());
    }

    @Test
    void catchesUpMissedOccurrencesAndIsIdempotent() {
        recurring.add(TxnKind.EXPENSE, 1_000, rent, Frequency.WEEKLY, LocalDate.of(2026, 11, 1), null, null);

        assertEquals(5, recurring.generateDue(LocalDate.of(2026, 11, 29)));   // 1, 8, 15, 22, 29
        assertEquals(0, recurring.generateDue(LocalDate.of(2026, 11, 29)));   // nothing new
        assertEquals(1, recurring.generateDue(LocalDate.of(2026, 12, 6)));    // next week appears
        assertEquals(6, generatedDates().size());
    }

    @Test
    void futureStartCreatesNothingYet() {
        recurring.add(TxnKind.INCOME, 5_000_000, TestSupport.category(db, "Salary", TxnKind.INCOME),
                Frequency.MONTHLY, LocalDate.of(2027, 1, 1), null, "Salary");
        assertEquals(0, recurring.generateDue(LocalDate.of(2026, 12, 4)));
    }

    @Test
    void endDateStopsTheRuleAndDeactivatesIt() {
        recurring.add(TxnKind.EXPENSE, 1_000, rent, Frequency.MONTHLY,
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 3, 20), null);

        assertEquals(3, recurring.generateDue(LocalDate.of(2026, 12, 1)));    // Jan, Feb, Mar only
        RecurringRule r = recurring.list().get(0);
        assertFalse(r.active());
    }

    @Test
    void pausedRulesAreSkipped() {
        RecurringRule r = recurring.add(TxnKind.EXPENSE, 1_000, rent, Frequency.DAILY, LocalDate.of(2026, 11, 1), null, null);
        recurring.setActive(r.id(), false);
        assertEquals(0, recurring.generateDue(LocalDate.of(2026, 11, 10)));
    }

    @Test
    void yearlyRuleHandlesLeapDay() {
        LocalDate start = LocalDate.of(2024, 2, 29);
        assertEquals(LocalDate.of(2025, 2, 28), RecurringService.advance(start, start, Frequency.YEARLY));
        assertEquals(LocalDate.of(2028, 2, 29),
                RecurringService.advance(LocalDate.of(2027, 2, 28), start, Frequency.YEARLY));
    }

    @Test
    void rejectsInvalidRules() {
        long salary = TestSupport.category(db, "Salary", TxnKind.INCOME);
        assertThrows(IllegalArgumentException.class, () ->
                recurring.add(TxnKind.EXPENSE, 100, salary, Frequency.MONTHLY, LocalDate.of(2026, 1, 1), null, null));
        assertThrows(IllegalArgumentException.class, () ->
                recurring.add(TxnKind.EXPENSE, 100, rent, Frequency.MONTHLY, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 4, 1), null));
    }
}
