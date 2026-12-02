package com.budgetly.service;

import com.budgetly.dao.LedgerDao;
import com.budgetly.dao.ReservedExpenseDao;
import com.budgetly.dao.SettingDao;
import com.budgetly.dao.TxnDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.BalanceSummary;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.TxnKind;

/**
 * Total Balance  = opening balance + all income - all expenses
 *                  (debt repayments/collections are ordinary transactions, so they are included)
 * Safe-to-Spend  = Total Balance - active reservations - payables still owed
 */
public class BalanceService {

    static final String OPENING_BALANCE_KEY = "opening_balance_minor";

    private final DatabaseManager db;
    private final SettingDao settingDao = new SettingDao();
    private final TxnDao txnDao = new TxnDao();
    private final LedgerDao ledgerDao = new LedgerDao();
    private final ReservedExpenseDao reservedDao = new ReservedExpenseDao();

    public BalanceService(DatabaseManager db) {
        this.db = db;
    }

    public BalanceSummary summary() {
        return db.query(conn -> {
            long opening = settingDao.getLong(conn, OPENING_BALANCE_KEY, 0);
            long income = txnDao.sumByKind(conn, TxnKind.INCOME, null, null, false);
            long expense = txnDao.sumByKind(conn, TxnKind.EXPENSE, null, null, false);
            long total = opening + income - expense;

            long reserved = reservedDao.sumActive(conn);
            long payables = ledgerDao.sumRemaining(conn, LedgerDirection.PAYABLE);
            long receivables = ledgerDao.sumRemaining(conn, LedgerDirection.RECEIVABLE);
            return new BalanceSummary(total, reserved, payables, receivables, total - reserved - payables);
        });
    }

    public long openingBalance() {
        return db.query(conn -> settingDao.getLong(conn, OPENING_BALANCE_KEY, 0));
    }

    public void setOpeningBalance(long minor) {
        db.inTransaction(conn -> {
            settingDao.set(conn, OPENING_BALANCE_KEY, Long.toString(minor));
            return null;
        });
    }
}
