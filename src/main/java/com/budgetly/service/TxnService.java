package com.budgetly.service;

import com.budgetly.dao.CategoryDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.Category;
import com.budgetly.model.CategoryTotal;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;

import java.time.LocalDate;
import java.util.List;

/** Everyday income/expense entries. Debt repayments are NOT created here; see LedgerService. */
public class TxnService {

    private final DatabaseManager db;
    private final TxnDao txnDao = new TxnDao();
    private final CategoryDao categoryDao = new CategoryDao();

    public TxnService(DatabaseManager db) {
        this.db = db;
    }

    public Txn add(TxnKind kind, long amountMinor, long categoryId, Long paymentMethodId,
                   LocalDate date, String note) {
        return db.inTransaction(conn -> {
            validate(conn, kind, amountMinor, categoryId, date);
            long id = txnDao.insert(conn, new Txn(0, kind, amountMinor, categoryId, paymentMethodId, date, note));
            return txnDao.findById(conn, id).orElseThrow();
        });
    }

    public Txn update(Txn t) {
        return db.inTransaction(conn -> {
            Txn existing = txnDao.findById(conn, t.id())
                    .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + t.id()));
            requireNotSystem(conn, existing.categoryId());
            validate(conn, t.kind(), t.amountMinor(), t.categoryId(), t.date());
            txnDao.update(conn, t);
            return txnDao.findById(conn, t.id()).orElseThrow();
        });
    }

    public void delete(long id) {
        db.inTransaction(conn -> {
            Txn existing = txnDao.findById(conn, id)
                    .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + id));
            requireNotSystem(conn, existing.categoryId());
            txnDao.delete(conn, id);
            return null;
        });
    }

    public List<Txn> search(TxnFilter filter) {
        return db.query(conn -> txnDao.search(conn, filter));
    }

    /** Real spending/income: debt repayments and collections are left out. */
    public long total(TxnKind kind, LocalDate from, LocalDate to) {
        return db.query(conn -> txnDao.sumByKind(conn, kind, from, to, true));
    }

    public List<CategoryTotal> totalsByCategory(TxnKind kind, LocalDate from, LocalDate to) {
        return db.query(conn -> txnDao.sumByCategory(conn, kind, from, to, true));
    }

    public List<Category> categories(TxnKind kind) {
        return db.query(conn -> categoryDao.findByKind(conn, kind, false));
    }

    /** id -> name for every category (including system ones), for displaying transactions. */
    public java.util.Map<Long, String> categoryNames() {
        return db.query(conn -> {
            java.util.Map<Long, String> map = new java.util.HashMap<>();
            for (Category c : categoryDao.findAll(conn)) map.put(c.id(), c.name());
            return map;
        });
    }

    // ------------------------------------------------------------------

    private void validate(java.sql.Connection conn, TxnKind kind, long amountMinor, long categoryId,
                          LocalDate date) throws Exception {
        if (amountMinor <= 0) throw new IllegalArgumentException("Amount must be greater than zero");
        if (date == null) throw new IllegalArgumentException("Date is required");
        Category c = categoryDao.findById(conn, categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found: " + categoryId));
        if (c.kind() != kind) {
            throw new IllegalArgumentException("Category '" + c.name() + "' is for " + c.kind() + ", not " + kind);
        }
        if (c.system()) {
            throw new IllegalArgumentException("'" + c.name() + "' is managed automatically by the Ledger");
        }
    }

    private void requireNotSystem(java.sql.Connection conn, long categoryId) throws Exception {
        Category c = categoryDao.findById(conn, categoryId).orElseThrow();
        if (c.system()) {
            throw new IllegalStateException("This entry belongs to a debt settlement. Change it from the Ledger.");
        }
    }
}
