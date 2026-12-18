package com.budgetly.service;

import com.budgetly.dao.ArchiveDao;
import com.budgetly.dao.SettingDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.TxnKind;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Freezes every COMPLETED month into month_archive (income, spending, closing balance, category totals).
 * Database triggers (migration V3) delete archives that become outdated, so this method only ever has
 * to fill in the missing ones. Calling it repeatedly is cheap and safe.
 */
public class ArchiveService {

    private final DatabaseManager db;
    private final ArchiveDao dao = new ArchiveDao();
    private final SettingDao settingDao = new SettingDao();

    public ArchiveService(DatabaseManager db) {
        this.db = db;
    }

    /** Archives all missing months before {@code currentMonth}. Returns how many were written. */
    public int archiveCompletedMonths(YearMonth currentMonth) {
        return db.inTransaction(conn -> {
            var first = dao.firstMonth(conn);
            if (first.isEmpty()) return 0;

            Set<String> existing = dao.archivedKeys(conn);
            Map<String, Long> netAll = dao.netAllByMonth(conn);
            Map<String, long[]> totals = dao.realTotalsByMonth(conn);
            List<ArchiveDao.MonthCategoryRow> categoryRows = dao.categoryTotalsByMonth(conn);

            long running = settingDao.getLong(conn, BalanceService.OPENING_BALANCE_KEY, 0);
            int written = 0;

            for (YearMonth m = YearMonth.parse(first.get()); m.isBefore(currentMonth); m = m.plusMonths(1)) {
                String key = m.toString();                       // "2026-11"
                running += netAll.getOrDefault(key, 0L);         // balance carries through quiet months too
                if (existing.contains(key)) continue;

                long[] t = totals.getOrDefault(key, new long[2]);
                dao.insertMonth(conn, key, t[0], t[1], running);
                for (ArchiveDao.MonthCategoryRow row : categoryRows) {
                    if (row.month().equals(key)) dao.insertCategory(conn, key, row.categoryId(), row.kind(), row.totalMinor());
                }
                written++;
            }
            return written;
        });
    }
}
