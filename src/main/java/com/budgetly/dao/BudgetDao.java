package com.budgetly.dao;

import com.budgetly.model.BudgetStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class BudgetDao {

    /** One budget per category: setting it again replaces the old limit. */
    public void upsert(Connection conn, long categoryId, long limitMinor, int alertAtPct) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO budget(category_id, limit_minor, alert_at_pct) VALUES(?,?,?) " +
                "ON CONFLICT(category_id) DO UPDATE SET limit_minor = excluded.limit_minor, " +
                "alert_at_pct = excluded.alert_at_pct")) {
            ps.setLong(1, categoryId);
            ps.setLong(2, limitMinor);
            ps.setInt(3, alertAtPct);
            ps.executeUpdate();
        }
    }

    public void delete(Connection conn, long categoryId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM budget WHERE category_id = ?")) {
            ps.setLong(1, categoryId);
            ps.executeUpdate();
        }
    }

    /** Every budget with what was spent in that category between the two dates (inclusive). */
    public List<BudgetStatus> statuses(Connection conn, LocalDate from, LocalDate to) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT b.category_id, c.name, c.color_hex, b.limit_minor, b.alert_at_pct, " +
                "       COALESCE((SELECT SUM(t.amount_minor) FROM txn t " +
                "                 WHERE t.category_id = b.category_id AND t.kind = 'EXPENSE' " +
                "                   AND t.txn_date >= ? AND t.txn_date <= ?), 0) AS spent " +
                "FROM budget b JOIN category c ON c.id = b.category_id ORDER BY c.name")) {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            try (ResultSet rs = ps.executeQuery()) {
                List<BudgetStatus> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new BudgetStatus(rs.getLong("category_id"), rs.getString("name"),
                            rs.getString("color_hex"), rs.getLong("limit_minor"),
                            rs.getLong("spent"), rs.getInt("alert_at_pct")));
                }
                return out;
            }
        }
    }
}
