package com.budgetly.service;

import com.budgetly.dao.CategoryDao;
import com.budgetly.dao.RecurringDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.Category;
import com.budgetly.model.Frequency;
import com.budgetly.model.RecurringRule;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnKind;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Rules that automatically create transactions (rent, salary, subscriptions). */
public class RecurringService {

    private final DatabaseManager db;
    private final RecurringDao dao = new RecurringDao();
    private final TxnDao txnDao = new TxnDao();
    private final CategoryDao categoryDao = new CategoryDao();

    public RecurringService(DatabaseManager db) {
        this.db = db;
    }

    public RecurringRule add(TxnKind kind, long amountMinor, long categoryId, Frequency frequency,
                             LocalDate start, LocalDate end, String note) {
        if (amountMinor <= 0) throw new IllegalArgumentException("Amount must be greater than zero");
        if (start == null) throw new IllegalArgumentException("Start date is required");
        if (end != null && end.isBefore(start)) throw new IllegalArgumentException("End date cannot be before the start date");
        return db.inTransaction(conn -> {
            Category c = categoryDao.findById(conn, categoryId)
                    .orElseThrow(() -> new IllegalArgumentException("Category not found: " + categoryId));
            if (c.kind() != kind || c.system()) throw new IllegalArgumentException("Invalid category for a " + kind);
            long id = dao.insert(conn, kind, amountMinor, categoryId, null, note, frequency, start, end);
            return dao.findAll(conn).stream().filter(r -> r.id() == id).findFirst().orElseThrow();
        });
    }

    public List<RecurringRule> list() {
        return db.query(dao::findAll);
    }

    public void setActive(long id, boolean active) {
        db.inTransaction(conn -> { dao.setActive(conn, id, active); return null; });
    }

    public void delete(long id) {
        db.inTransaction(conn -> { dao.delete(conn, id); return null; });
    }

    /**
     * Creates every transaction that has come due up to {@code today}, including missed ones
     * (if the app was closed for 3 months, 3 monthly rent payments are created). Safe to call repeatedly.
     * Returns how many transactions were created.
     */
    public int generateDue(LocalDate today) {
        return db.inTransaction(conn -> {
            int created = 0;
            for (RecurringRule r : dao.findDue(conn, today)) {
                LocalDate next = r.nextDueDate();
                boolean active = true;
                int guard = 0;                       // safety net against runaway loops
                while (!next.isAfter(today) && guard++ < 5000) {
                    if (r.endDate() != null && next.isAfter(r.endDate())) { active = false; break; }
                    txnDao.insert(conn, new Txn(0, r.kind(), r.amountMinor(), r.categoryId(),
                            r.paymentMethodId(), next, r.note()), r.id());
                    created++;
                    next = advance(next, r.startDate(), r.frequency());
                }
                if (r.endDate() != null && next.isAfter(r.endDate())) active = false;
                dao.updateSchedule(conn, r.id(), next, active);
            }
            return created;
        });
    }

    /**
     * The next occurrence after {@code current}. Monthly/yearly rules keep the ORIGINAL day of month,
     * clamped for short months: a rule starting on the 31st runs Jan 31, Feb 28, Mar 31 (not Mar 28).
     */
    static LocalDate advance(LocalDate current, LocalDate start, Frequency frequency) {
        return switch (frequency) {
            case DAILY -> current.plusDays(1);
            case WEEKLY -> current.plusWeeks(1);
            case MONTHLY -> {
                YearMonth ym = YearMonth.from(current).plusMonths(1);
                yield ym.atDay(Math.min(start.getDayOfMonth(), ym.lengthOfMonth()));
            }
            case YEARLY -> {
                YearMonth ym = YearMonth.of(current.getYear() + 1, start.getMonth());
                yield ym.atDay(Math.min(start.getDayOfMonth(), ym.lengthOfMonth()));
            }
        };
    }
}
