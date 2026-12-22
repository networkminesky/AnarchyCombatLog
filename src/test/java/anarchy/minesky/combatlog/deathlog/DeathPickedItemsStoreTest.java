package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.deathlog.DeathModels.PickedItemEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathPickedItemsStoreTest {

    @TempDir
    Path temp;

    @Test
    void insertMergeListAndPreview() throws Exception {
        Class.forName("org.sqlite.JDBC");
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + temp.resolve("picked.db"));
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("CREATE TABLE deaths (id INTEGER PRIMARY KEY)");
            statement.execute("INSERT INTO deaths (id) VALUES (42)");
            DeathPickedItemsStore.ensureSchema(statement);
        }

        PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO death_picked_items (
                  death_log_id, picker_name, picker_uuid, picked_at, amount, item_bytes, item_label
                ) VALUES (?,?,?,?,?,?,?)
                """);
        PreparedStatement merge = connection.prepareStatement(
                "UPDATE death_picked_items SET amount = amount + ?, picked_at = ? WHERE id=?");
        PreparedStatement count = connection.prepareStatement(
                "SELECT COUNT(*) FROM death_picked_items WHERE death_log_id=?");
        PreparedStatement list = connection.prepareStatement("""
                SELECT id, death_log_id, picker_name, picker_uuid, picked_at, amount, item_bytes, item_label
                FROM death_picked_items WHERE death_log_id=?
                ORDER BY picked_at ASC, id ASC LIMIT ? OFFSET ?
                """);
        PreparedStatement preview = connection.prepareStatement("""
                SELECT item_label, picker_name FROM death_picked_items
                WHERE death_log_id=? ORDER BY picked_at ASC, id ASC LIMIT ?
                """);

        byte[] bytes = new byte[] {1, 2, 3};
        PickedItemEntry first = new PickedItemEntry(0L, 42L, "PlayerA", null, 1000L, 10, bytes, "10x Diamond");
        DeathPickedItemsStore.insertOrMerge(connection, insert, merge, count, first);

        PickedItemEntry partial = new PickedItemEntry(0L, 42L, "PlayerA", null, 2000L, 6, bytes, "6x Diamond");
        DeathPickedItemsStore.insertOrMerge(connection, insert, merge, count, partial);

        assertEquals(1, DeathPickedItemsStore.countRows(count, 42L));
        List<PickedItemEntry> rows = DeathPickedItemsStore.list(list, 42L, 45, 0);
        assertEquals(1, rows.size());
        assertEquals(16, rows.getFirst().amount());

        List<String> lines = DeathPickedItemsStore.previewLines(preview, 42L, 5);
        assertEquals(1, lines.size());
        assertTrue(lines.getFirst().contains("PlayerA"));

        connection.close();
    }
}