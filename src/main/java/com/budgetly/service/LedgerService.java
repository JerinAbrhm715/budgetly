package com.budgetly.service;

import com.budgetly.dao.CategoryDao;
import com.budgetly.dao.LedgerDao;
import com.budgetly.dao.PersonDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.LedgerSettlement;
import com.budgetly.model.LedgerStatus;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnKind;

import java.time.LocalDate;
import java.util.List;

/**
 * IOUs. Every partial payment is one settlement row AND one real transaction
 * (expense when I repay, income when someone repays me), created together in one DB transaction.
 */
public class LedgerService {

    static final String REPAYMENT_CATEGORY = "Debt Repayment";
    static final String COLLECTION_CATEGORY = "Debt Collection";

    private final DatabaseManager db;
    private final LedgerDao ledgerDao = new LedgerDao();
    private final PersonDao personDao = new PersonDao();
    private final TxnDao txnDao = new TxnDao();
    private final CategoryDao categoryDao = new CategoryDao();

    public LedgerService(DatabaseManager db) {
        this.db = db;
    }

    public LedgerEntry createEntry(LedgerDirection direction, String personName, long amountMinor,
                                   LocalDate createdOn, LocalDate dueDate, String note) {
        if (amountMinor <= 0) throw new IllegalArgumentException("Amount must be greater than zero");
        if (personName == null || personName.isBlank()) throw new IllegalArgumentException("Person name is required");
        if (createdOn == null) throw new IllegalArgumentException("Date is required");
        if (dueDate != null && dueDate.isBefore(createdOn)) {
            throw new IllegalArgumentException("Due date cannot be before the start date");
        }
        return db.inTransaction(conn -> {
            long personId = personDao.findOrCreate(conn, personName.strip());
            long id = ledgerDao.insertEntry(conn, direction, personId, amountMinor, createdOn, dueDate, note);
            return ledgerDao.findEntry(conn, id).orElseThrow();
        });
    }

    /** Records a (partial or final) repayment/collection and returns the updated entry. */
    public LedgerEntry recordSettlement(long entryId, long amountMinor, LocalDate date, String note) {
        if (amountMinor <= 0) throw new IllegalArgumentException("Amount must be greater than zero");
        if (date == null) throw new IllegalArgumentException("Date is required");
        return db.inTransaction(conn -> {
            LedgerEntry e = ledgerDao.findEntry(conn, entryId)
                    .orElseThrow(() -> new IllegalArgumentException("Ledger entry not found: " + entryId));
            if (!e.status().isActive()) {
                throw new IllegalStateException("This entry is already " + e.status());
            }
            if (amountMinor > e.remainingMinor()) {
                throw new IllegalArgumentException("Amount exceeds the remaining balance");
            }

            boolean iPay = e.direction() == LedgerDirection.PAYABLE;
            TxnKind kind = iPay ? TxnKind.EXPENSE : TxnKind.INCOME;
            long categoryId = categoryDao
                    .findByName(conn, iPay ? REPAYMENT_CATEGORY : COLLECTION_CATEGORY, kind)
                    .orElseThrow(() -> new IllegalStateException("System category missing (migration not applied?)"))
                    .id();
            String label = (iPay ? "Repaid to " : "Collected from ") + e.personName();
            long txnId = txnDao.insert(conn, new Txn(0, kind, amountMinor, categoryId, null, date, label));

            ledgerDao.insertSettlement(conn, entryId, amountMinor, date, note, txnId);
            LedgerStatus next = (amountMinor == e.remainingMinor()) ? LedgerStatus.SETTLED : LedgerStatus.PARTIAL;
            ledgerDao.updateStatus(conn, entryId, next);
            return ledgerDao.findEntry(conn, entryId).orElseThrow();
        });
    }

    /** Undo a settlement (e.g. entered by mistake): removes it and its transaction, then fixes the status. */
    public LedgerEntry deleteSettlement(long settlementId) {
        return db.inTransaction(conn -> {
            LedgerSettlement s = ledgerDao.findSettlement(conn, settlementId)
                    .orElseThrow(() -> new IllegalArgumentException("Settlement not found: " + settlementId));
            ledgerDao.deleteSettlement(conn, settlementId);
            if (s.txnId() != null) txnDao.delete(conn, s.txnId());

            LedgerEntry e = ledgerDao.findEntry(conn, s.ledgerEntryId()).orElseThrow();
            if (e.status() != LedgerStatus.CANCELLED) {
                ledgerDao.updateStatus(conn, e.id(), e.settledMinor() == 0 ? LedgerStatus.OPEN : LedgerStatus.PARTIAL);
            }
            return ledgerDao.findEntry(conn, e.id()).orElseThrow();
        });
    }

    public void cancelEntry(long entryId) {
        db.inTransaction(conn -> {
            ledgerDao.updateStatus(conn, entryId, LedgerStatus.CANCELLED);
            return null;
        });
    }

    public LedgerEntry get(long entryId) {
        return db.query(conn -> ledgerDao.findEntry(conn, entryId)
                .orElseThrow(() -> new IllegalArgumentException("Ledger entry not found: " + entryId)));
    }

    public List<LedgerEntry> list(LedgerDirection direction, boolean activeOnly) {
        return db.query(conn -> ledgerDao.findEntries(conn, direction, activeOnly));
    }

    public List<LedgerEntry> overdue(LocalDate today) {
        return list(null, true).stream().filter(e -> e.isOverdue(today)).toList();
    }

    public List<com.budgetly.model.Person> people() {
        return db.query(personDao::findAll);
    }

    public List<LedgerSettlement> settlements(long entryId) {
        return db.query(conn -> ledgerDao.findSettlements(conn, entryId));
    }
}
