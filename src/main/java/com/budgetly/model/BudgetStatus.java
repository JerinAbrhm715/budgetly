package com.budgetly.model;

/** One category's budget for one month. */
public record BudgetStatus(long categoryId, String categoryName, String colorHex,
                           long limitMinor, long spentMinor, int alertAtPct) {

    /** 0.0 .. (can exceed 1.0 when over budget). */
    public double ratio() { return limitMinor == 0 ? 0 : (double) spentMinor / limitMinor; }

    public long remainingMinor() { return limitMinor - spentMinor; }

    /** OVER only when strictly above the limit; WARNING from the alert threshold up to the limit. */
    public BudgetLevel level() {
        if (spentMinor > limitMinor) return BudgetLevel.OVER;
        if (spentMinor * 100 >= limitMinor * alertAtPct) return BudgetLevel.WARNING;
        return BudgetLevel.OK;
    }
}
