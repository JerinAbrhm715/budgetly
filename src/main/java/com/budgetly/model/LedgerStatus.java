package com.budgetly.model;

public enum LedgerStatus {
    OPEN, PARTIAL, SETTLED, CANCELLED;

    public boolean isActive() { return this == OPEN || this == PARTIAL; }
}
