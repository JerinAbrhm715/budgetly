package com.budgetly.model;

import java.util.List;

/** Month A (earlier) versus month B (later). */
public record MonthComparison(MonthSummary a, MonthSummary b, List<ComparisonRow> rows) {

    /** (to - from) / |from| * 100. Null when from is 0 but to is not (a percentage would be meaningless). */
    public static Double variancePct(long from, long to) {
        if (from == 0) return to == 0 ? 0.0 : null;
        return (to - from) * 100.0 / Math.abs(from);
    }

    public Double incomeChangePct()  { return variancePct(a.incomeMinor(), b.incomeMinor()); }
    public Double expenseChangePct() { return variancePct(a.expenseMinor(), b.expenseMinor()); }
    public Double netChangePct()     { return variancePct(a.netSavingsMinor(), b.netSavingsMinor()); }
    public Double closingChangePct() { return variancePct(a.closingBalanceMinor(), b.closingBalanceMinor()); }
}
