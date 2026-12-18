package com.budgetly.model;

/** One category compared across two months. variancePct is null when it cannot be computed (was zero). */
public record ComparisonRow(long categoryId, String categoryName, String colorHex,
                            long aMinor, long bMinor, Double variancePct) {
    public long changeMinor() { return bMinor - aMinor; }
}
