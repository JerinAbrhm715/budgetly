package com.budgetly.model;

import java.time.LocalDate;

public record ReservedExpense(long id, String title, long amountMinor, LocalDate plannedDate,
                              Long categoryId, String note, ReservedStatus status, Long spentTxnId) { }
