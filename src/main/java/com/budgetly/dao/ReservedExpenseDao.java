package com.budgetly.dao;

import com.budgetly.model.ReservedExpense;
import com.budgetly.model.ReservedStatus;
import com.budgetly.util.Jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ReservedExpenseDao {

    public long insert(Connection conn, String title, long amountMinor, LocalDate plannedDate,
                       Long categoryId, String note) throws SQLException {
        try (PreparedStatement ps = Jdbc.prepareInsert(conn,
                "INSERT INTO reserved_expense(title, amount_minor, planned_date, category_id, note) " +
                "VALUES(?,?,?,?,?)")) {
            ps.setString(1, title);
            ps.setLong(2, amountMinor);
            Jdbc.setDateOrNull(ps, 3, plannedDate);
            Jdbc.setLongOrNull(ps, 4, categoryId);
            ps.setString(5, note);
            ps.executeUpdate();
            return Jdbc.generatedId(ps);
        }
    }

    public Optional<ReservedExpense> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM reserved_expense WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public List<ReservedExpense> findByStatus(Connection conn, ReservedStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM reserved_expense WHERE status = ? ORDER BY planned_date IS NULL, planned_date, id")) {
            ps.setString(1, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                List<ReservedExpense> out = new ArrayList<>();
                while (rs.next()) out.add(map(rs));
                return out;
            }
        }
    }

    public void updateStatus(Connection conn, long id, ReservedStatus status, Long spentTxnId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE reserved_expense SET status = ?, spent_txn_id = ? WHERE id = ?")) {
            ps.setString(1, status.name());
            Jdbc.setLongOrNull(ps, 2, spentTxnId);
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    public long sumActive(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(amount_minor), 0) FROM reserved_expense WHERE status = 'ACTIVE'");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private ReservedExpense map(ResultSet rs) throws SQLException {
        return new ReservedExpense(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getLong("amount_minor"),
                Jdbc.dateOrNull(rs, "planned_date"),
                Jdbc.longOrNull(rs, "category_id"),
                rs.getString("note"),
                ReservedStatus.valueOf(rs.getString("status")),
                Jdbc.longOrNull(rs, "spent_txn_id"));
    }
}
