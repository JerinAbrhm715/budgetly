package com.budgetly.service;

import com.budgetly.dao.CategoryDao;
import com.budgetly.db.DatabaseManager;
import com.budgetly.model.TxnKind;

import java.nio.file.Path;

final class TestSupport {
    private TestSupport() { }

    /** A brand-new, fully migrated database in a temp folder. */
    static DatabaseManager newDb(Path dir) {
        DatabaseManager db = DatabaseManager.forFile(dir.resolve("test.db"));
        db.initialize();
        return db;
    }

    static long category(DatabaseManager db, String name, TxnKind kind) {
        return db.query(c -> new CategoryDao().findByName(c, name, kind).orElseThrow().id());
    }
}
