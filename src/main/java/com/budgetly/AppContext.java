package com.budgetly;

import com.budgetly.db.DatabaseManager;
import com.budgetly.service.BalanceService;
import com.budgetly.service.LedgerService;
import com.budgetly.service.ReservedExpenseService;
import com.budgetly.service.SettingsService;
import com.budgetly.service.TxnService;
import com.budgetly.theme.ThemeManager;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;

/**
 * The one object that holds every service. Views receive it in their constructor
 * (simple "dependency injection" without a framework).
 *
 * dataVersion is an observable counter: any code that changes data calls notifyDataChanged(),
 * and every view that listens reloads itself. That is how the KPI cards, dashboard and tables
 * stay in sync without knowing about each other.
 */
public final class AppContext {

    public final DatabaseManager db;
    public final TxnService txns;
    public final LedgerService ledger;
    public final ReservedExpenseService reserved;
    public final BalanceService balance;
    public final SettingsService settings;
    public final ThemeManager theme;

    private final IntegerProperty dataVersion = new SimpleIntegerProperty(0);

    private AppContext(DatabaseManager db) {
        this.db = db;
        this.txns = new TxnService(db);
        this.ledger = new LedgerService(db);
        this.reserved = new ReservedExpenseService(db);
        this.balance = new BalanceService(db);
        this.settings = new SettingsService(db);
        this.theme = new ThemeManager(settings);
    }

    public static AppContext create() {
        DatabaseManager db = DatabaseManager.getInstance();
        db.initialize();
        return new AppContext(db);
    }

    public ReadOnlyIntegerProperty dataVersionProperty() {
        return dataVersion;
    }

    /** Call on the JavaFX thread after any change to the data. */
    public void notifyDataChanged() {
        dataVersion.set(dataVersion.get() + 1);
    }
}
