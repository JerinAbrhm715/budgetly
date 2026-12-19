package com.budgetly.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Everything a report needs, computed once by ReportService, so PDF/CSV/Excel always show identical numbers.
 *
 * Balance identity (checked by tests):
 *   opening + income - expense + debtCollected - debtRepaid = closing
 * Income/expense are REAL activity; debt repayments/collections are shown separately.
 */
public record ReportData(LocalDate from, LocalDate to, LocalDate generatedOn,
                         long openingBalanceMinor, long incomeMinor, long expenseMinor,
                         long debtRepaidMinor, long debtCollectedMinor, long closingBalanceMinor,
                         List<CategoryTotal> expenseByCategory, List<CategoryTotal> incomeByCategory,
                         List<Row> rows,
                         long payablesMinor, long receivablesMinor, long reservedMinor) {

    /** One transaction line, oldest first. */
    public record Row(LocalDate date, TxnKind kind, String category, String note,
                      long amountMinor, boolean debtMovement) {

        /** Income positive, expense negative (handy for spreadsheets). */
        public long signedMinor() { return kind == TxnKind.INCOME ? amountMinor : -amountMinor; }
    }

    public long netSavingsMinor() { return incomeMinor - expenseMinor; }
}
