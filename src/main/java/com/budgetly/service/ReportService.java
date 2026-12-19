package com.budgetly.service;

import com.budgetly.dao.CategoryDao;
import com.budgetly.dao.LedgerDao;
import com.budgetly.dao.ReservedExpenseDao;
import com.budgetly.dao.SettingDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.Category;
import com.budgetly.model.CategoryTotal;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.ReportData;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Gathers the numbers for a date range. Pure data: the writers decide how it looks. */
public class ReportService {

    private final DatabaseManager db;
    private final CategoryDao categoryDao = new CategoryDao();
    private final TxnDao txnDao = new TxnDao();
    private final SettingDao settingDao = new SettingDao();
    private final LedgerDao ledgerDao = new LedgerDao();
    private final ReservedExpenseDao reservedDao = new ReservedExpenseDao();

    public ReportService(DatabaseManager db) {
        this.db = db;
    }

    /** Both dates are inclusive. {@code today} is only stamped on the report ("generated on"). */
    public ReportData build(LocalDate from, LocalDate to, LocalDate today) {
        if (from == null || to == null) throw new IllegalArgumentException("Choose both a start and an end date");
        if (to.isBefore(from)) throw new IllegalArgumentException("The end date is before the start date");

        return db.query(conn -> {
            Map<Long, Category> categories = new HashMap<>();
            for (Category c : categoryDao.findAll(conn)) categories.put(c.id(), c);

            List<Txn> txns = new ArrayList<>(txnDao.search(conn, new TxnFilter(from, to, null, null, null)));
            txns.sort(Comparator.comparing(Txn::date).thenComparingLong(Txn::id));    // oldest first

            long income = 0, expense = 0, repaid = 0, collected = 0;
            Map<Long, Long> expenseTotals = new LinkedHashMap<>();
            Map<Long, Long> incomeTotals = new LinkedHashMap<>();
            List<ReportData.Row> rows = new ArrayList<>();

            for (Txn t : txns) {
                Category c = categories.get(t.categoryId());
                boolean debt = c != null && c.system();
                rows.add(new ReportData.Row(t.date(), t.kind(), c == null ? "?" : c.name(), t.note(),
                        t.amountMinor(), debt));
                if (debt) {
                    if (t.kind() == TxnKind.EXPENSE) repaid += t.amountMinor(); else collected += t.amountMinor();
                } else if (t.kind() == TxnKind.EXPENSE) {
                    expense += t.amountMinor();
                    expenseTotals.merge(t.categoryId(), t.amountMinor(), Long::sum);
                } else {
                    income += t.amountMinor();
                    incomeTotals.merge(t.categoryId(), t.amountMinor(), Long::sum);
                }
            }

            long opening = settingDao.getLong(conn, BalanceService.OPENING_BALANCE_KEY, 0);
            long openingAtStart = opening + txnDao.netUpTo(conn, from.minusDays(1));
            long closingAtEnd = opening + txnDao.netUpTo(conn, to);

            return new ReportData(from, to, today, openingAtStart, income, expense, repaid, collected, closingAtEnd,
                    totals(expenseTotals, categories), totals(incomeTotals, categories), rows,
                    ledgerDao.sumRemaining(conn, LedgerDirection.PAYABLE),
                    ledgerDao.sumRemaining(conn, LedgerDirection.RECEIVABLE),
                    reservedDao.sumActive(conn));
        });
    }

    private List<CategoryTotal> totals(Map<Long, Long> sums, Map<Long, Category> categories) {
        List<CategoryTotal> out = new ArrayList<>();
        sums.forEach((id, total) -> {
            Category c = categories.get(id);
            out.add(new CategoryTotal(id, c == null ? "?" : c.name(), c == null ? "#9AA0A6" : c.colorHex(), total));
        });
        out.sort(Comparator.comparingLong(CategoryTotal::totalMinor).reversed());
        return out;
    }
}
