package com.budgetly.ui;

import com.budgetly.model.Txn;
import com.budgetly.model.TxnKind;
import com.budgetly.util.Money;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class UiFormat {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private UiFormat() { }

    public static String date(LocalDate d) {
        return d == null ? "" : DATE.format(d);
    }

    /** "+12.5%" / "-8.0%"; "n/a" when there is no baseline to compare with. */
    public static String percent(Double pct) {
        return pct == null ? "n/a" : String.format(Locale.ROOT, "%+.1f%%", pct);
    }

    /** "+₹500.00" for income, "-₹80.00" for expenses. */
    public static String signed(Txn t) {
        return (t.kind() == TxnKind.INCOME ? "+" : "-") + Money.format(t.amountMinor());
    }
}
