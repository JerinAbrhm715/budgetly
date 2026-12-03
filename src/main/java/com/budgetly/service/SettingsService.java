package com.budgetly.service;

import com.budgetly.dao.SettingDao;
import com.budgetly.db.DatabaseManager;

/** Small key/value preferences (theme, colours...) stored in the app_setting table. */
public class SettingsService {

    private final DatabaseManager db;
    private final SettingDao dao = new SettingDao();

    public SettingsService(DatabaseManager db) {
        this.db = db;
    }

    public String get(String key, String defaultValue) {
        return db.query(conn -> dao.get(conn, key, defaultValue));
    }

    public void set(String key, String value) {
        db.inTransaction(conn -> {
            dao.set(conn, key, value);
            return null;
        });
    }
}
