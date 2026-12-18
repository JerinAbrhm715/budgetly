package com.budgetly.service;

import com.budgetly.dao.ArchiveDao;
import com.budgetly.dao.SettingDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.CategoryTotal;
import com.budgetly.model.ComparisonRow;
import com.budgetly.model.MonthComparison;
import com.budgetly.model.MonthSummary;
import com.budgetly.model.TxnKind;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Month summaries, trends and comparisons.
 * Completed months come from the archive (fast, frozen); the current month is always computed live.
 */
public class AnalyticsService {

    private final DatabaseManager db;
    private final ArchiveService archive;
    private final ArchiveDao archiveDao = new ArchiveDao();
    private final TxnDao txnDao = new TxnDao();
    private final SettingDao settingDao = new SettingDao();

    public AnalyticsService(DatabaseManager db, ArchiveService archive) {
        this.db = db;
        this.archive = archive;
    }

    public MonthSummary month(YearMonth month, YearMonth current) {
        if (month.isBefore(current)) archive.archiveCompletedMonths(current);   // fill any gaps first
        return read(month, current);
    }

    /** The last {@code count} months ending at {@code current}, oldest first. */
    public List<MonthSummary> trend(YearMonth current, int count) {
        archive.archiveCompletedMonths(current);
        List<MonthSummary> out = new ArrayList<>();
        for (int i = count - 1; i >= 0; i--) out.add(read(current.minusMonths(i), current));
        return out;
    }

    public MonthComparison compare(YearMonth a, YearMonth b, YearMonth current) {
        archive.archiveCompletedMonths(current);
        MonthSummary sa = read(a, current);
        MonthSummary sb = read(b, current);

        Map<Long, long[]> amounts = new LinkedHashMap<>();   // categoryId -> [a, b]
        Map<Long, CategoryTotal> meta = new LinkedHashMap<>();
        for (CategoryTotal c : sa.expenseCategories()) { amounts.computeIfAbsent(c.categoryId(), k -> new long[2])[0] = c.totalMinor(); meta.put(c.categoryId(), c); }
        for (CategoryTotal c : sb.expenseCategories()) { amounts.computeIfAbsent(c.categoryId(), k -> new long[2])[1] = c.totalMinor(); meta.putIfAbsent(c.categoryId(), c); }

        List<ComparisonRow> rows = new ArrayList<>();
        amounts.forEach((id, v) -> rows.add(new ComparisonRow(id, meta.get(id).categoryName(), meta.get(id).colorHex(),
                v[0], v[1], MonthComparison.variancePct(v[0], v[1]))));
        rows.sort(Comparator.comparingLong((ComparisonRow r) -> r.aMinor() + r.bMinor()).reversed());
        return new MonthComparison(sa, sb, rows);
    }

    // ------------------------------------------------------------------

    private MonthSummary read(YearMonth month, YearMonth current) {
        if (month.isBefore(current)) {
            var archived = db.query(conn -> {
                var row = archiveDao.findMonth(conn, month.toString());
                if (row.isEmpty()) return java.util.Optional.<MonthSummary>empty();
                List<CategoryTotal> cats = archiveDao.findCategories(conn, month.toString(), TxnKind.EXPENSE);
                return java.util.Optional.of(new MonthSummary(month, row.get()[0], row.get()[1], row.get()[2], true, cats));
            });
            if (archived.isPresent()) return archived.get();
        }
        return live(month);
    }

    private MonthSummary live(YearMonth month) {
        return db.query(conn -> {
            var from = month.atDay(1);
            var to = month.atEndOfMonth();
            long income = txnDao.sumByKind(conn, TxnKind.INCOME, from, to, true);
            long expense = txnDao.sumByKind(conn, TxnKind.EXPENSE, from, to, true);
            long closing = settingDao.getLong(conn, BalanceService.OPENING_BALANCE_KEY, 0) + txnDao.netUpTo(conn, to);
            return new MonthSummary(month, income, expense, closing, false,
                    txnDao.sumByCategory(conn, TxnKind.EXPENSE, from, to, true));
        });
    }
}
