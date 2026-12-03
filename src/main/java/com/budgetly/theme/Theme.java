package com.budgetly.theme;

/** A built-in colour preset. accentHex/backgroundHex mirror the CSS file, so pickers can show them. */
public record Theme(String id, String displayName, String stylesheet, String accentHex, String backgroundHex) { }
