package com.budgetly.service;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.BudgetLevel;
import com.budgetly.model.BudgetStatus;
import com.budgetly.model.TxnKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BudgetServiceTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);

    private DatabaseManager db;
    private BudgetService budgets;
    private TxnService txns;
    private long food;

    @BeforeEach
    void setUp(@TempDir Path dir) {
        db = TestSupport.newDb(dir);
        budgets = new BudgetService(db);
        txns = new TxnService(db);
        food = TestSupport.category(db, "Food & Dining", TxnKind.EXPENSE);
    }

    private void spend(long minor, LocalDate date) {
        txns.add(TxnKind.EXPENSE, minor, food, null, date, null);
    }

    @Test
    void levelsFollowTheAlertThresholdAndLimit() {
        budgets.set(food, 10_000, 80);

        spend(7_999, LocalDate.of(2026, 11, 3));
        assertEquals(BudgetLevel.OK, budgets.statuses(NOV).get(0).level());

        spend(1, LocalDate.of(2026, 11, 4));               // exactly 80%
        assertEquals(BudgetLevel.WARNING, budgets.statuses(NOV).get(0).level());

        spend(2_000, LocalDate.of(2026, 11, 5));           // exactly 100%: used up, not yet over
        assertEquals(BudgetLevel.WARNING, budgets.statuses(NOV).get(0).level());

        spend(1, LocalDate.of(2026, 11, 6));               // 100.01%
        BudgetStatus s = budgets.statuses(NOV).get(0);
        assertEquals(BudgetLevel.OVER, s.level());
        assertEquals(10_001, s.spentMinor());
    }

    @Test
    void onlyCountsTheRequestedMonth() {
        budgets.set(food, 10_000, 80);
        spend(5_000, LocalDate.of(2026, 10, 31));
        spend(3_000, LocalDate.of(2026, 11, 1));
        spend(4_000, LocalDate.of(2026, 12, 1));

        assertEquals(3_000, budgets.statuses(NOV).get(0).spentMinor());
        assertEquals(5_000, budgets.statuses(YearMonth.of(2026, 10)).get(0).spentMinor());
    }

    @Test
    void settingAgainReplacesTheLimitAndRemoveDeletesIt() {
        budgets.set(food, 10_000, 80);
        budgets.set(food, 25_000, 90);
        List<BudgetStatus> list = budgets.statuses(NOV);
        assertEquals(1, list.size());
        assertEquals(25_000, list.get(0).limitMinor());
        assertEquals(90, list.get(0).alertAtPct());

        budgets.remove(food);
        assertEquals(0, budgets.statuses(NOV).size());
    }

    @Test
    void alertsListsOnlyProblemBudgets() {
        long groceries = TestSupport.category(db, "Groceries", TxnKind.EXPENSE);
        budgets.set(food, 10_000, 80);
        budgets.set(groceries, 10_000, 80);
        spend(9_000, LocalDate.of(2026, 11, 3));
        assertEquals(1, budgets.alerts(NOV).size());
        assertEquals("Food & Dining", budgets.alerts(NOV).get(0).categoryName());
    }

    @Test
    void rejectsInvalidBudgets() {
        long salary = TestSupport.category(db, "Salary", TxnKind.INCOME);
        long repayment = TestSupport.category(db, "Debt Repayment", TxnKind.EXPENSE);
        assertThrows(IllegalArgumentException.class, () -> budgets.set(food, 0, 80));
        assertThrows(IllegalArgumentException.class, () -> budgets.set(food, 100, 0));
        assertThrows(IllegalArgumentException.class, () -> budgets.set(food, 100, 101));
        assertThrows(IllegalArgumentException.class, () -> budgets.set(salary, 100, 80));
        assertThrows(IllegalArgumentException.class, () -> budgets.set(repayment, 100, 80));
    }
}
