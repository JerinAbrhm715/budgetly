package com.budgetly.model;

import java.time.LocalDate;

public record LedgerEntry(long id, LedgerDirection direction, long personId, String personName,
                          long principalMinor, long settledMinor, LocalDate createdOn,
                          LocalDate dueDate, String note, LedgerStatus status) {

    public long remainingMinor() { return principalMinor - settledMinor; }

    public boolean isOverdue(LocalDate today) {
        return status.isActive() && dueDate != null && dueDate.isBefore(today);
    }
}
