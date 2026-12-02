package com.budgetly.dao;

import com.budgetly.model.Person;
import com.budgetly.util.Jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PersonDao {

    /** Returns the id of the person with this name (case-insensitive), creating them if needed. */
    public long findOrCreate(Connection conn, String name) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM person WHERE name = ? COLLATE NOCASE")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong(1);
            }
        }
        try (PreparedStatement ps = Jdbc.prepareInsert(conn, "INSERT INTO person(name) VALUES(?)")) {
            ps.setString(1, name);
            ps.executeUpdate();
            return Jdbc.generatedId(ps);
        }
    }

    public List<Person> findAll(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, name, phone, note FROM person ORDER BY name COLLATE NOCASE");
             ResultSet rs = ps.executeQuery()) {
            List<Person> out = new ArrayList<>();
            while (rs.next()) {
                out.add(new Person(rs.getLong("id"), rs.getString("name"),
                        rs.getString("phone"), rs.getString("note")));
            }
            return out;
        }
    }
}
