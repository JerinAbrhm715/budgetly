package com.budgetly.model;

import java.time.LocalDate;

public record RecurringRule(long id, TxnKind kind, long amountMinor, long categoryId, Long paymentMethodId,
                            String note, Frequency frequency, LocalDate startDate, LocalDate endDate,
                            LocalDate nextDueDate, boolean active) { }
