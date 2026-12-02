package com.budgetly.dao;

import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.LedgerSettlement;
import com.budgetly.model.LedgerStatus;
import com.budgetly.util.Jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class LedgerDao {

    /** settled_minor is derived from the settlement rows, never stored. */
    private static final String ENTRY_SELECT =
            "SELECT e.id, e.direction, e.person_id, p.name AS person_name, e.principal_minor, " +
            "       e.created_on, e.due_date, e.note, e.status, " +
            "       COALESCE((SELECT SUM(s.amount_minor) FROM ledger_settlement s " +
            "                 WHERE s.ledger_entry_id = e.id), 0) AS settled_minor " +
            "FROM ledger_entry e JOIN person p ON p.id = e.person_id";

    public long insertEntry(Connection conn, LedgerDirection direction, long personId, long principalMinor,
                            LocalDate createdOn, LocalDate dueDate, String note) throws SQLException {
        try (PreparedStatement ps = Jdbc.prepareInsert(conn,
                "INSERT INTO ledger_entry(direction, person_id, principal_minor, created_on, due_date, note) " +
                "VALUES(?,?,?,?,?,?)")) {
            ps.setString(1, direction.name());
            ps.setLong(2, personId);
            ps.setLong(3, principalMinor);
            ps.setString(4, createdOn.toString());
            Jdbc.setDateOrNull(ps, 5, dueDate);
            ps.setString(6, note);
            ps.executeUpdate();
            return Jdbc.generatedId(ps);
        }
    }

    public Optional<LedgerEntry> findEntry(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(ENTRY_SELECT + " WHERE e.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapEntry(rs)) : Optional.empty();
            }
        }
    }

    /** direction may be null (both). activeOnly = OPEN/PARTIAL only. Soonest due date first. */
    public List<LedgerEntry> findEntries(Connection conn, LedgerDirection direction,
                                         boolean activeOnly) throws SQLException {
        StringBuilder sql = new StringBuilder(ENTRY_SELECT + " WHERE 1=1");
        if (direction != null) sql.append(" AND e.direction = ?");
        if (activeOnly) sql.append(" AND e.status IN ('OPEN','PARTIAL')");
        sql.append(" ORDER BY e.due_date IS NULL, e.due_date, e.id");
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (direction != null) ps.setString(1, direction.name());
            try (ResultSet rs = ps.executeQuery()) {
                List<LedgerEntry> out = new ArrayList<>();
                while (rs.next()) out.add(mapEntry(rs));
                return out;
            }
        }
    }

    public void updateStatus(Connection conn, long entryId, LedgerStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE ledger_entry SET status = ? WHERE id = ?")) {
            ps.setString(1, status.name());
            ps.setLong(2, entryId);
            ps.executeUpdate();
        }
    }

    public long insertSettlement(Connection conn, long entryId, long amountMinor, LocalDate settledOn,
                                 String note, Long txnId) throws SQLException {
        try (PreparedStatement ps = Jdbc.prepareInsert(conn,
                "INSERT INTO ledger_settlement(ledger_entry_id, amount_minor, settled_on, note, txn_id) " +
                "VALUES(?,?,?,?,?)")) {
            ps.setLong(1, entryId);
            ps.setLong(2, amountMinor);
            ps.setString(3, settledOn.toString());
            ps.setString(4, note);
            Jdbc.setLongOrNull(ps, 5, txnId);
            ps.executeUpdate();
            return Jdbc.generatedId(ps);
        }
    }

    public Optional<LedgerSettlement> findSettlement(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM ledger_settlement WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapSettlement(rs)) : Optional.empty();
            }
        }
    }

    public List<LedgerSettlement> findSettlements(Connection conn, long entryId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM ledger_settlement WHERE ledger_entry_id = ? ORDER BY settled_on, id")) {
            ps.setLong(1, entryId);
            try (ResultSet rs = ps.executeQuery()) {
                List<LedgerSettlement> out = new ArrayList<>();
                while (rs.next()) out.add(mapSettlement(rs));
                return out;
            }
        }
    }

    public void deleteSettlement(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM ledger_settlement WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    /** Total still outstanding for active entries in one direction (uses the v_ledger_balance view). */
    public long sumRemaining(Connection conn, LedgerDirection direction) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(remaining_minor), 0) FROM v_ledger_balance " +
                "WHERE direction = ? AND status IN ('OPEN','PARTIAL')")) {
            ps.setString(1, direction.name());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private LedgerEntry mapEntry(ResultSet rs) throws SQLException {
        return new LedgerEntry(
                rs.getLong("id"),
                LedgerDirection.valueOf(rs.getString("direction")),
                rs.getLong("person_id"),
                rs.getString("person_name"),
                rs.getLong("principal_minor"),
                rs.getLong("settled_minor"),
                LocalDate.parse(rs.getString("created_on")),
                Jdbc.dateOrNull(rs, "due_date"),
                rs.getString("note"),
                LedgerStatus.valueOf(rs.getString("status")));
    }

    private LedgerSettlement mapSettlement(ResultSet rs) throws SQLException {
        return new LedgerSettlement(
                rs.getLong("id"),
                rs.getLong("ledger_entry_id"),
                rs.getLong("amount_minor"),
                LocalDate.parse(rs.getString("settled_on")),
                rs.getString("note"),
                Jdbc.longOrNull(rs, "txn_id"));
    }
}
