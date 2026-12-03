package com.budgetly.dao;

import com.budgetly.model.Category;
import com.budgetly.model.TxnKind;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class CategoryDao {

    private static final String SELECT =
            "SELECT id, name, kind, color_hex, icon_code, is_archived, is_system FROM category";

    public List<Category> findByKind(Connection conn, TxnKind kind, boolean includeSystem) throws SQLException {
        String sql = SELECT + " WHERE kind = ? AND is_archived = 0" +
                (includeSystem ? "" : " AND is_system = 0") + " ORDER BY name";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, kind.name());
            try (ResultSet rs = ps.executeQuery()) {
                List<Category> out = new ArrayList<>();
                while (rs.next()) out.add(map(rs));
                return out;
            }
        }
    }

    /** Every category including system and archived ones (for turning ids into names). */
    public List<Category> findAll(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " ORDER BY name");
             ResultSet rs = ps.executeQuery()) {
            List<Category> out = new ArrayList<>();
            while (rs.next()) out.add(map(rs));
            return out;
        }
    }

    public Optional<Category> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Category> findByName(Connection conn, String name, TxnKind kind) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE name = ? AND kind = ?")) {
            ps.setString(1, name);
            ps.setString(2, kind.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private Category map(ResultSet rs) throws SQLException {
        return new Category(
                rs.getLong("id"),
                rs.getString("name"),
                TxnKind.valueOf(rs.getString("kind")),
                rs.getString("color_hex"),
                rs.getString("icon_code"),
                rs.getInt("is_archived") == 1,
                rs.getInt("is_system") == 1);
    }
}
