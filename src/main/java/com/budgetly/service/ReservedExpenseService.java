package com.budgetly.service;

import com.budgetly.dao.CategoryDao;
import com.budgetly.dao.ReservedExpenseDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.ReservedExpense;
import com.budgetly.model.ReservedStatus;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnKind;

import java.time.LocalDate;
import java.util.List;

/** Money you have "locked away" for planned spending. Reserving never changes your total balance. */
public class ReservedExpenseService {

    private final DatabaseManager db;
    private final ReservedExpenseDao dao = new ReservedExpenseDao();
    private final TxnDao txnDao = new TxnDao();
    private final CategoryDao categoryDao = new CategoryDao();

    public ReservedExpenseService(DatabaseManager db) {
        this.db = db;
    }

    public ReservedExpense reserve(String title, long amountMinor, LocalDate plannedDate,
                                   Long categoryId, String note) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title is required");
        if (amountMinor <= 0) throw new IllegalArgumentException("Amount must be greater than zero");
        return db.inTransaction(conn -> {
            long id = dao.insert(conn, title.strip(), amountMinor, plannedDate, categoryId, note);
            return dao.findById(conn, id).orElseThrow();
        });
    }

    public void cancel(long id) {
        db.inTransaction(conn -> {
            requireActive(conn, id);
            dao.updateStatus(conn, id, ReservedStatus.CANCELLED, null);
            return null;
        });
    }

    /**
     * The planned expense actually happened: release the reservation and record a REAL expense.
     * Both happen atomically, so the money is never counted twice nor lost.
     * actualAmountMinor may be null (use the reserved amount).
     */
    public Txn markSpent(long id, LocalDate date, Long paymentMethodId, Long actualAmountMinor) {
        return db.inTransaction(conn -> {
            ReservedExpense r = requireActive(conn, id);
            long amount = actualAmountMinor != null ? actualAmountMinor : r.amountMinor();
            if (amount <= 0) throw new IllegalArgumentException("Amount must be greater than zero");

            long categoryId = r.categoryId() != null
                    ? r.categoryId()
                    : categoryDao.findByName(conn, "Other", TxnKind.EXPENSE).orElseThrow().id();
            long txnId = txnDao.insert(conn,
                    new Txn(0, TxnKind.EXPENSE, amount, categoryId, paymentMethodId, date, r.title()));
            dao.updateStatus(conn, id, ReservedStatus.SPENT, txnId);
            return txnDao.findById(conn, txnId).orElseThrow();
        });
    }

    public List<ReservedExpense> listActive() {
        return db.query(conn -> dao.findByStatus(conn, ReservedStatus.ACTIVE));
    }

    public long totalActive() {
        return db.query(dao::sumActive);
    }

    private ReservedExpense requireActive(java.sql.Connection conn, long id) throws Exception {
        ReservedExpense r = dao.findById(conn, id)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found: " + id));
        if (r.status() != ReservedStatus.ACTIVE) {
            throw new IllegalStateException("Reservation is already " + r.status());
        }
        return r;
    }
}
