package com.budgetly.model;

import java.time.YearMonth;
import java.util.List;

/** Real income/spending for a month (debt repayments excluded) plus the cash balance at month end. */
public record MonthSummary(YearMonth month, long incomeMinor, long expenseMinor, long closingBalanceMinor,
                           boolean fromArchive, List<CategoryTotal> expenseCategories) {

    public long netSavingsMinor() { return incomeMinor - expenseMinor; }
}
