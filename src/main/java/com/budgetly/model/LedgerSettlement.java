package com.budgetly.model;

import java.time.LocalDate;

public record LedgerSettlement(long id, long ledgerEntryId, long amountMinor, LocalDate settledOn,
                               String note, Long txnId) { }
