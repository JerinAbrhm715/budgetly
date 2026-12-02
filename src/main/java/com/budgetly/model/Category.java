package com.budgetly.model;

public record Category(long id, String name, TxnKind kind, String colorHex, String iconCode,
                       boolean archived, boolean system) { }
