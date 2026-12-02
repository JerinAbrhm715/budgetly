package com.budgetly.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class SettingDao {

    public String get(Connection conn, String key, String defaultValue) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT value FROM app_setting WHERE key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : defaultValue;
            }
        }
    }

    public long getLong(Connection conn, String key, long defaultValue) throws SQLException {
        String v = get(conn, key, null);
        return (v == null || v.isBlank()) ? defaultValue : Long.parseLong(v);
    }

    public void set(Connection conn, String key, String value) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO app_setting(key, value) VALUES(?, ?) " +
                "ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        }
    }
}
