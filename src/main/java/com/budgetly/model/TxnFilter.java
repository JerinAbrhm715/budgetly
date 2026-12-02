package com.budgetly.model;

import java.time.LocalDate;

/** Any field may be null, meaning "don't filter on this". */
public record TxnFilter(LocalDate from, LocalDate to, TxnKind kind, Long categoryId, String text) {
    public static TxnFilter all() { return new TxnFilter(null, null, null, null, null); }
}
