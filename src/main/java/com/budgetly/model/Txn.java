package com.budgetly.model;

import java.time.LocalDate;

/** One money-in or money-out record. Use id = 0 for a not-yet-saved transaction. */
public record Txn(long id, TxnKind kind, long amountMinor, long categoryId,
                  Long paymentMethodId, LocalDate date, String note) { }
