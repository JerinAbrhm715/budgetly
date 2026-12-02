package com.budgetly.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Converts between user text ("1,234.50"), stored minor units (123450) and display text. */
public final class Money {

    private static final Locale INDIA = Locale.forLanguageTag("en-IN");

    private Money() { }

    /** "12.50" -> 1250. Accepts symbols/commas ("₹1,234"). More than 2 decimals is rejected, not rounded. */
    public static long parse(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Amount is required");
        String cleaned = text.replaceAll("[^0-9.\\-]", "");
        if (cleaned.isEmpty() || cleaned.equals("-") || cleaned.equals(".")) {
            throw new IllegalArgumentException("Invalid amount: " + text);
        }
        try {
            return new BigDecimal(cleaned)
                    .setScale(2, RoundingMode.UNNECESSARY)
                    .movePointRight(2)
                    .longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("Invalid amount: " + text, e);
        }
    }

    /** 1250 -> "₹12.50" (Indian digit grouping). */
    public static String format(long minor) {
        return NumberFormat.getCurrencyInstance(INDIA).format(BigDecimal.valueOf(minor, 2));
    }
}
