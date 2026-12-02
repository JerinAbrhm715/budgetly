package com.budgetly.model;

/**
 * totalBalance      = cash you actually have
 * reservedMinor     = locked for planned future spending
 * payablesMinor     = still owed to other people
 * receivablesMinor  = others owe you (informational; NOT counted as safe money until collected)
 * safeToSpend       = totalBalance - reserved - payables
 */
public record BalanceSummary(long totalBalanceMinor, long reservedMinor, long payablesMinor,
                             long receivablesMinor, long safeToSpendMinor) { }
