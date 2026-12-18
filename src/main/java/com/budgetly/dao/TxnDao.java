package com.budgetly.dao;

import com.budgetly.model.CategoryTotal;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;
import com.budgetly.util.Jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class TxnDao {

    public long insert(Connection conn, Txn t) throws SQLException {
        return insert(conn, t, null);
    }

    /** recurringRuleId links a generated transaction back to the rule that created it (may be null). */
    public long insert(Connection conn, Txn t, Long recurringRuleId) throws SQLException {
        try (PreparedStatement ps = Jdbc.prepareInsert(conn,
                "INSERT INTO txn(kind, amount_minor, category_id, payment_method_id, txn_date, note, recurring_rule_id) " +
                "VALUES(?,?,?,?,?,?,?)")) {
            ps.setString(1, t.kind().name());
            ps.setLong(2, t.amountMinor());
            ps.setLong(3, t.categoryId());
            Jdbc.setLongOrNull(ps, 4, t.paymentMethodId());
            ps.setString(5, t.date().toString());
            ps.setString(6, t.note());
            Jdbc.setLongOrNull(ps, 7, recurringRuleId);
            ps.executeUpdate();
            return Jdbc.generatedId(ps);
        }
    }

    /** Net cash movement (income minus expenses, ALL categories) up to and including a date. */
    public long netUpTo(Connection conn, LocalDate to) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(CASE kind WHEN 'INCOME' THEN amount_minor ELSE -amount_minor END), 0) " +
                "FROM txn WHERE txn_date <= ?")) {
            ps.setString(1, to.toString());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public void update(Connection conn, Txn t) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE txn SET kind=?, amount_minor=?, category_id=?, payment_method_id=?, " +
                "txn_date=?, note=? WHERE id=?")) {
            ps.setString(1, t.kind().name());
            ps.setLong(2, t.amountMinor());
            ps.setLong(3, t.categoryId());
            Jdbc.setLongOrNull(ps, 4, t.paymentMethodId());
            ps.setString(5, t.date().toString());
            ps.setString(6, t.note());
            ps.setLong(7, t.id());
            ps.executeUpdate();
        }
    }

    public void delete(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM txn WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public Optional<Txn> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM txn WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Builds the WHERE clause dynamically, but ALWAYS with ? placeholders (never string concatenation of values). */
    public List<Txn> search(Connection conn, TxnFilter f) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM txn WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (f.from() != null)       { sql.append(" AND txn_date >= ?");  params.add(f.from().toString()); }
        if (f.to() != null)         { sql.append(" AND txn_date <= ?");  params.add(f.to().toString()); }
        if (f.kind() != null)       { sql.append(" AND kind = ?");       params.add(f.kind().name()); }
        if (f.categoryId() != null) { sql.append(" AND category_id = ?"); params.add(f.categoryId()); }
        if (f.text() != null && !f.text().isBlank()) {
            sql.append(" AND note LIKE ?");
            params.add("%" + f.text().strip() + "%");
        }
        sql.append(" ORDER BY txn_date DESC, id DESC");

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                List<Txn> out = new ArrayList<>();
                while (rs.next()) out.add(map(rs));
                return out;
            }
        }
    }

    /** Sum of one kind between two dates (either may be null). excludeSystem hides debt repayments/collections. */
    public long sumByKind(Connection conn, TxnKind kind, LocalDate from, LocalDate to,
                          boolean excludeSystem) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT COALESCE(SUM(t.amount_minor), 0) FROM txn t " +
                "JOIN category c ON c.id = t.category_id WHERE t.kind = ?");
        List<Object> params = new ArrayList<>();
        params.add(kind.name());
        if (from != null) { sql.append(" AND t.txn_date >= ?"); params.add(from.toString()); }
        if (to != null)   { sql.append(" AND t.txn_date <= ?"); params.add(to.toString()); }
        if (excludeSystem) sql.append(" AND c.is_system = 0");

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public List<CategoryTotal> sumByCategory(Connection conn, TxnKind kind, LocalDate from, LocalDate to,
                                             boolean excludeSystem) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT c.id, c.name, c.color_hex, SUM(t.amount_minor) AS total " +
                "FROM txn t JOIN category c ON c.id = t.category_id WHERE t.kind = ?");
        List<Object> params = new ArrayList<>();
        params.add(kind.name());
        if (from != null) { sql.append(" AND t.txn_date >= ?"); params.add(from.toString()); }
        if (to != null)   { sql.append(" AND t.txn_date <= ?"); params.add(to.toString()); }
        if (excludeSystem) sql.append(" AND c.is_system = 0");
        sql.append(" GROUP BY c.id ORDER BY total DESC");

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                List<CategoryTotal> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new CategoryTotal(rs.getLong("id"), rs.getString("name"),
                            rs.getString("color_hex"), rs.getLong("total")));
                }
                return out;
            }
        }
    }

    private Txn map(ResultSet rs) throws SQLException {
        return new Txn(
                rs.getLong("id"),
                TxnKind.valueOf(rs.getString("kind")),
                rs.getLong("amount_minor"),
                rs.getLong("category_id"),
                Jdbc.longOrNull(rs, "payment_method_id"),
                LocalDate.parse(rs.getString("txn_date")),
                rs.getString("note"));
    }
}
