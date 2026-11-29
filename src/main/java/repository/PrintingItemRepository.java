package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import model.Printing;
import utils.DBConnection;

public class PrintingItemRepository {

    private static volatile boolean schemaChecked = false;

    public static void ensureSchema(Connection con) {
        if (schemaChecked) return;
        try (java.sql.Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(printing_items)")) {
            boolean hasSize = false;
            while (rs.next()) {
                if ("size".equalsIgnoreCase(rs.getString("name"))) {
                    hasSize = true;
                    break;
                }
            }
            if (!hasSize) {
                st.execute("ALTER TABLE printing_items ADD COLUMN size TEXT");
            }
            schemaChecked = true;
        } catch (Exception ignored) {}
    }

    /* ================= INSERT ================= */

    public void save(Connection con, String jobItemUuid, Printing p) {
        ensureSchema(con);
        String uuid = (p.getUuid() == null || p.getUuid().isBlank()) 
                      ? utils.ClientIdentifiers.newUuidString() 
                      : p.getUuid();
        p.setUuid(uuid);

        String sql = """
            INSERT INTO printing_items
            (uuid, job_item_uuid, qty, units, size, color, side, with_ctp, notes, amount, sets, sync_status, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', datetime('now'), datetime('now'))
        """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, uuid);
            ps.setString(2, jobItemUuid);
            ps.setInt(3, p.getQty());
            ps.setString(4, p.getUnits());
            ps.setString(5, p.getSize());
            ps.setString(6, p.getColor());
            ps.setString(7, p.getSide());
            ps.setInt(8, p.isWithCtp() ? 1 : 0);
            ps.setString(9, p.getNotes());
            ps.setDouble(10, p.getAmount());
            ps.setString(11, p.getSets());
            ps.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to save Printing item", e);
        }
    }

    /* ================= FETCH ================= */

    public Printing findByJobItemUuid(String jobItemUuid) {
        String sql = """
            SELECT uuid, job_item_uuid, qty, units, size, color, side, with_ctp, notes, amount, sets, sync_status, sync_version, created_at, updated_at
            FROM printing_items
            WHERE job_item_uuid = ? AND COALESCE(is_deleted, 0) = 0
        """;

        try (Connection con = DBConnection.getConnection()) {
            ensureSchema(con);
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, jobItemUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Printing p = new Printing();
                        p.setUuid(rs.getString("uuid"));
                        p.setJobItemUuid(rs.getString("job_item_uuid"));
                        p.setQty(rs.getInt("qty"));
                        p.setUnits(rs.getString("units"));
                        p.setSize(rs.getString("size"));
                        p.setColor(rs.getString("color"));
                        p.setSide(rs.getString("side"));
                        p.setWithCtp(rs.getInt("with_ctp") == 1);
                        p.setNotes(rs.getString("notes"));
                        p.setAmount(rs.getDouble("amount"));
                        p.setSets(rs.getString("sets"));
                        p.setSyncStatus(rs.getString("sync_status"));
                        p.setSyncVersion(rs.getInt("sync_version"));
                        p.setCreatedAt(rs.getString("created_at"));
                        p.setUpdatedAt(rs.getString("updated_at"));
                        return p;
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to fetch Printing item", e);
        }
        return null;
    }

    /* ================= UPDATE ================= */

    public void update(Connection con, Printing p) {
        ensureSchema(con);
        String sql = """
            UPDATE printing_items
            SET qty = ?, units = ?, size = ?, color = ?, side = ?, with_ctp = ?,
                notes = ?, amount = ?, sets = ?, updated_at = datetime('now'), sync_status = 'PENDING'
            WHERE uuid = ?
        """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, p.getQty());
            ps.setString(2, p.getUnits());
            ps.setString(3, p.getSize());
            ps.setString(4, p.getColor());
            ps.setString(5, p.getSide());
            ps.setInt(6, p.isWithCtp() ? 1 : 0);
            ps.setString(7, p.getNotes());
            ps.setDouble(8, p.getAmount());
            ps.setString(9, p.getSets());
            ps.setString(10, p.getUuid());
            ps.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to update Printing item", e);
        }
    }

    /* ================= DELETE ================= */

    public void deleteByJobItemUuid(Connection con, String jobItemUuid) {
        String sql = "UPDATE printing_items SET is_deleted = 1, updated_at = datetime('now'), sync_status = 'PENDING' WHERE job_item_uuid = ?";

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, jobItemUuid);
            ps.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to delete Printing item", e);
        }
    }
}
