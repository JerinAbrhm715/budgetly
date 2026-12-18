package com.budgetly.model;

public enum Frequency {
    DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly"), YEARLY("Yearly");

    private final String label;
    Frequency(String label) { this.label = label; }
    public String label() { return label; }
}
