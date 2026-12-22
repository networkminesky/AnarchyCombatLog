package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.deathlog.DeathModels.PickedItemEntry;

import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Operações SQLite para {@code death_picked_items} (usado na thread do {@link DeathDatabase}).
 */
final class DeathPickedItemsStore {

    private DeathPickedItemsStore() {
    }

    static void ensureSchema(Statement statement) throws SQLException {
        statement.execute("PRAGMA foreign_keys=ON");
        statement.execute("""
                CREATE TABLE IF NOT EXISTS death_picked_items (
                  id INTEGER PRIMARY KEY,
                  death_log_id INTEGER NOT NULL,
                  picker_name TEXT NOT NULL,
                  picker_uuid BLOB,
                  picked_at INTEGER NOT NULL,
                  amount INTEGER NOT NULL,
                  item_bytes BLOB NOT NULL,
                  item_label TEXT NOT NULL,
                  FOREIGN KEY (death_log_id) REFERENCES deaths(id) ON DELETE CASCADE
                )
                """);
        statement.execute("CREATE INDEX IF NOT EXISTS idx_death_picked_items_log ON death_picked_items(death_log_id)");
    }

    static void deleteForDeath(PreparedStatement stmt, long deathLogId) throws SQLException {
        if (stmt == null) {
            return;
        }
        stmt.setLong(1, deathLogId);
        stmt.executeUpdate();
    }

    static void purgeForDeathsOlderThan(PreparedStatement stmt, long cutoff) throws SQLException {
        if (stmt == null) {
            return;
        }
        stmt.setLong(1, cutoff);
        stmt.executeUpdate();
    }

    static void insertOrMerge(
            Connection connection,
            PreparedStatement insertStmt,
            PreparedStatement mergeStmt,
            PreparedStatement countStmt,
            PickedItemEntry draft
    ) throws SQLException {
        if (insertStmt == null || draft == null || draft.deathLogId() <= 0L) {
            return;
        }
        int rows = countRows(countStmt, draft.deathLogId());
        long mergeTarget = findMergeRow(connection, draft.deathLogId(), draft.pickerName(), draft.itemBytes());
        if (mergeTarget > 0L && mergeStmt != null) {
            mergeStmt.setInt(1, draft.amount());
            mergeStmt.setLong(2, draft.pickedAt());
            mergeStmt.setLong(3, mergeTarget);
            mergeStmt.executeUpdate();
            return;
        }
        if (!PickedItemMergePolicy.canInsertNewRow(rows)) {
            return;
        }
        insertStmt.setLong(1, draft.deathLogId());
        insertStmt.setString(2, draft.pickerName());
        if (draft.pickerUuid() == null) {
            insertStmt.setNull(3, Types.BLOB);
        } else {
            insertStmt.setBytes(3, uuidBytes(draft.pickerUuid()));
        }
        insertStmt.setLong(4, draft.pickedAt());
        insertStmt.setInt(5, draft.amount());
        insertStmt.setBytes(6, draft.itemBytes());
        insertStmt.setString(7, draft.itemLabel());
        insertStmt.executeUpdate();
    }

    static List<PickedItemEntry> list(
            PreparedStatement listStmt,
            long deathLogId,
            int limit,
            int offset
    ) throws SQLException {
        List<PickedItemEntry> entries = new ArrayList<>();
        if (listStmt == null) {
            return entries;
        }
        listStmt.setLong(1, deathLogId);
        listStmt.setInt(2, limit);
        listStmt.setInt(3, offset);
        try (ResultSet rs = listStmt.executeQuery()) {
            while (rs.next()) {
                byte[] pickerBytes = rs.getBytes("picker_uuid");
                entries.add(new PickedItemEntry(
                        rs.getLong("id"),
                        rs.getLong("death_log_id"),
                        rs.getString("picker_name"),
                        pickerBytes == null ? null : uuid(pickerBytes),
                        rs.getLong("picked_at"),
                        rs.getInt("amount"),
                        rs.getBytes("item_bytes"),
                        rs.getString("item_label")
                ));
            }
        }
        return entries;
    }

    static List<String> previewLines(PreparedStatement previewStmt, long deathLogId, int limit) throws SQLException {
        List<String> lines = new ArrayList<>();
        if (previewStmt == null) {
            return lines;
        }
        previewStmt.setLong(1, deathLogId);
        previewStmt.setInt(2, limit);
        try (ResultSet rs = previewStmt.executeQuery()) {
            while (rs.next()) {
                String label = rs.getString("item_label");
                String picker = rs.getString("picker_name");
                lines.add(PickedItemLabel.previewLine(label, picker));
            }
        }
        return lines;
    }

    static int countRows(PreparedStatement countStmt, long deathLogId) throws SQLException {
        if (countStmt == null) {
            return 0;
        }
        countStmt.setLong(1, deathLogId);
        try (ResultSet rs = countStmt.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static long findMergeRow(Connection connection, long deathLogId, String pickerName, byte[] itemBytes) throws SQLException {
        String sql = """
                SELECT id, item_bytes FROM death_picked_items
                WHERE death_log_id=? AND picker_name=? COLLATE NOCASE
                """;
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setLong(1, deathLogId);
            stmt.setString(2, pickerName);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    byte[] existing = rs.getBytes("item_bytes");
                    if (PickedItemMergePolicy.sameStack(existing, itemBytes)) {
                        return rs.getLong("id");
                    }
                }
            }
        }
        return 0L;
    }

    private static byte[] uuidBytes(UUID uuid) {
        byte[] bytes = new byte[16];
        ByteBuffer.wrap(bytes).putLong(uuid.getMostSignificantBits()).putLong(uuid.getLeastSignificantBits());
        return bytes;
    }

    private static UUID uuid(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}