package com.budgetly.service;

import com.budgetly.dao.BudgetDao;
import com.budgetly.dao.CategoryDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.BudgetLevel;
import com.budgetly.model.BudgetStatus;
import com.budgetly.model.Category;
import com.budgetly.model.TxnKind;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

/** Monthly spending limits per expense category. The same limit applies to every month. */
public class BudgetService {

    private final DatabaseManager db;
    private final BudgetDao dao = new BudgetDao();
    private final CategoryDao categoryDao = new CategoryDao();

    public BudgetService(DatabaseManager db) {
        this.db = db;
    }

    public void set(long categoryId, long limitMinor, int alertAtPct) {
        if (limitMinor <= 0) throw new IllegalArgumentException("Limit must be greater than zero");
        if (alertAtPct < 1 || alertAtPct > 100) throw new IllegalArgumentException("Alert level must be between 1 and 100");
        db.inTransaction(conn -> {
            Category c = categoryDao.findById(conn, categoryId)
                    .orElseThrow(() -> new IllegalArgumentException("Category not found: " + categoryId));
            if (c.kind() != TxnKind.EXPENSE || c.system()) {
                throw new IllegalArgumentException("Budgets can only be set on expense categories");
            }
            dao.upsert(conn, categoryId, limitMinor, alertAtPct);
            return null;
        });
    }

    public void remove(long categoryId) {
        db.inTransaction(conn -> {
            dao.delete(conn, categoryId);
            return null;
        });
    }

    /** All budgets for a month, most-used first. */
    public List<BudgetStatus> statuses(YearMonth month) {
        return db.query(conn -> dao.statuses(conn, month.atDay(1), month.atEndOfMonth())).stream()
                .sorted(Comparator.comparingDouble(BudgetStatus::ratio).reversed())
                .toList();
    }

    /** Budgets that have reached their alert level or gone over. */
    public List<BudgetStatus> alerts(YearMonth month) {
        return statuses(month).stream().filter(s -> s.level() != BudgetLevel.OK).toList();
    }
}
