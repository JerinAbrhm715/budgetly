package com.budgetly.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoneyTest {

    @Test
    void parsesPlainAndFormattedAmounts() {
        assertEquals(1250, Money.parse("12.50"));
        assertEquals(1250, Money.parse("12.5"));
        assertEquals(123400, Money.parse("₹1,234"));
        assertEquals(5, Money.parse("0.05"));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> Money.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("abc"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("12.505")); // never silently round money
    }

    @Test
    void formatsWithTwoDecimals() {
        assertTrue(Money.format(1250).contains("12.50"));
    }
}
