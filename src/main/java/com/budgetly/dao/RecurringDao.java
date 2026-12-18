package com.budgetly.dao;

import com.budgetly.model.Frequency;
import com.budgetly.model.RecurringRule;
import com.budgetly.model.TxnKind;
import com.budgetly.util.Jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class RecurringDao {

    public long insert(Connection conn, TxnKind kind, long amountMinor, long categoryId, Long paymentMethodId,
                       String note, Frequency frequency, LocalDate start, LocalDate end) throws SQLException {
        try (PreparedStatement ps = Jdbc.prepareInsert(conn,
                "INSERT INTO recurring_rule(kind, amount_minor, category_id, payment_method_id, note, " +
                "frequency, start_date, end_date, next_due_date) VALUES(?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, kind.name());
            ps.setLong(2, amountMinor);
            ps.setLong(3, categoryId);
            Jdbc.setLongOrNull(ps, 4, paymentMethodId);
            ps.setString(5, note);
            ps.setString(6, frequency.name());
            ps.setString(7, start.toString());
            Jdbc.setDateOrNull(ps, 8, end);
            ps.setString(9, start.toString());      // first occurrence is the start date itself
            ps.executeUpdate();
            return Jdbc.generatedId(ps);
        }
    }

    public List<RecurringRule> findAll(Connection conn) throws SQLException {
        return query(conn, "SELECT * FROM recurring_rule ORDER BY is_active DESC, next_due_date, id", null);
    }

    public List<RecurringRule> findDue(Connection conn, LocalDate today) throws SQLException {
        return query(conn, "SELECT * FROM recurring_rule WHERE is_active = 1 AND next_due_date <= ? ORDER BY id",
                today.toString());
    }

    public void updateSchedule(Connection conn, long id, LocalDate nextDue, boolean active) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE recurring_rule SET next_due_date = ?, is_active = ? WHERE id = ?")) {
            ps.setString(1, nextDue.toString());
            ps.setInt(2, active ? 1 : 0);
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    public void setActive(Connection conn, long id, boolean active) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE recurring_rule SET is_active = ? WHERE id = ?")) {
            ps.setInt(1, active ? 1 : 0);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public void delete(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM recurring_rule WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private List<RecurringRule> query(Connection conn, String sql, String param) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (param != null) ps.setString(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                List<RecurringRule> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new RecurringRule(
                            rs.getLong("id"),
                            TxnKind.valueOf(rs.getString("kind")),
                            rs.getLong("amount_minor"),
                            rs.getLong("category_id"),
                            Jdbc.longOrNull(rs, "payment_method_id"),
                            rs.getString("note"),
                            Frequency.valueOf(rs.getString("frequency")),
                            LocalDate.parse(rs.getString("start_date")),
                            Jdbc.dateOrNull(rs, "end_date"),
                            LocalDate.parse(rs.getString("next_due_date")),
                            rs.getInt("is_active") == 1));
                }
                return out;
            }
        }
    }
}
