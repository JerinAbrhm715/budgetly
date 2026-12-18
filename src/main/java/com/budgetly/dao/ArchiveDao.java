package com.budgetly.dao;

import com.budgetly.model.CategoryTotal;
import com.budgetly.model.TxnKind;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Reads the raw monthly aggregates and reads/writes the month_archive snapshot tables. */
public class ArchiveDao {

    public record MonthCategoryRow(String month, long categoryId, TxnKind kind, long totalMinor) { }

    public Optional<String> firstMonth(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT MIN(strftime('%Y-%m', txn_date)) FROM txn");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty();
        }
    }

    /** Net cash movement per month, ALL categories (so debt repayments affect balances). */
    public Map<String, Long> netAllByMonth(Connection conn) throws SQLException {
        Map<String, Long> out = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT strftime('%Y-%m', txn_date) AS m, " +
                "SUM(CASE kind WHEN 'INCOME' THEN amount_minor ELSE -amount_minor END) " +
                "FROM txn GROUP BY m");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.put(rs.getString(1), rs.getLong(2));
        }
        return out;
    }

    /** Real income/expense per month (system categories excluded): month -> [income, expense]. */
    public Map<String, long[]> realTotalsByMonth(Connection conn) throws SQLException {
        Map<String, long[]> out = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT strftime('%Y-%m', t.txn_date) AS m, t.kind, SUM(t.amount_minor) " +
                "FROM txn t JOIN category c ON c.id = t.category_id WHERE c.is_system = 0 GROUP BY m, t.kind");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                long[] pair = out.computeIfAbsent(rs.getString(1), k -> new long[2]);
                pair[TxnKind.valueOf(rs.getString(2)) == TxnKind.INCOME ? 0 : 1] = rs.getLong(3);
            }
        }
        return out;
    }

    public List<MonthCategoryRow> categoryTotalsByMonth(Connection conn) throws SQLException {
        List<MonthCategoryRow> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT strftime('%Y-%m', t.txn_date) AS m, t.category_id, t.kind, SUM(t.amount_minor) " +
                "FROM txn t JOIN category c ON c.id = t.category_id WHERE c.is_system = 0 " +
                "GROUP BY m, t.category_id, t.kind");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new MonthCategoryRow(rs.getString(1), rs.getLong(2),
                        TxnKind.valueOf(rs.getString(3)), rs.getLong(4)));
            }
        }
        return out;
    }

    public Set<String> archivedKeys(Connection conn) throws SQLException {
        Set<String> out = new HashSet<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT month_key FROM month_archive");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.add(rs.getString(1));
        }
        return out;
    }

    public void insertMonth(Connection conn, String key, long income, long expense, long closing) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO month_archive(month_key, total_income_minor, total_expense_minor, " +
                "net_savings_minor, closing_balance_minor) VALUES(?,?,?,?,?)")) {
            ps.setString(1, key);
            ps.setLong(2, income);
            ps.setLong(3, expense);
            ps.setLong(4, income - expense);
            ps.setLong(5, closing);
            ps.executeUpdate();
        }
    }

    public void insertCategory(Connection conn, String key, long categoryId, TxnKind kind, long total) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO month_archive_category(month_key, category_id, kind, total_minor) VALUES(?,?,?,?)")) {
            ps.setString(1, key);
            ps.setLong(2, categoryId);
            ps.setString(3, kind.name());
            ps.setLong(4, total);
            ps.executeUpdate();
        }
    }

    /** [income, expense, closingBalance] of an archived month, if it is archived. */
    public Optional<long[]> findMonth(Connection conn, String key) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT total_income_minor, total_expense_minor, closing_balance_minor " +
                "FROM month_archive WHERE month_key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)})
                        : Optional.empty();
            }
        }
    }

    public List<CategoryTotal> findCategories(Connection conn, String key, TxnKind kind) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT c.id, c.name, c.color_hex, a.total_minor FROM month_archive_category a " +
                "JOIN category c ON c.id = a.category_id WHERE a.month_key = ? AND a.kind = ? " +
                "ORDER BY a.total_minor DESC")) {
            ps.setString(1, key);
            ps.setString(2, kind.name());
            try (ResultSet rs = ps.executeQuery()) {
                List<CategoryTotal> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new CategoryTotal(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
                }
                return out;
            }
        }
    }
}
