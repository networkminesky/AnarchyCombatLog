package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.deathlog.DeathModels.BackTarget;
import anarchy.minesky.combatlog.deathlog.DeathModels.DeathDetail;
import anarchy.minesky.combatlog.deathlog.DeathModels.DeathRow;
import anarchy.minesky.combatlog.deathlog.DeathModels.NewDeath;

import java.io.File;
import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class DeathDatabase {

    private final AnarchyCombatLog plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "AnarchyCombatLog-Deaths");
        thread.setDaemon(true);
        return thread;
    });

    private Connection connection;
    private PreparedStatement insertStmt;
    private PreparedStatement updateSafeStmt;
    private PreparedStatement listStmt;
    private PreparedStatement listPlayerStmt;
    private PreparedStatement detailStmt;
    private PreparedStatement deleteStmt;
    private PreparedStatement latestStmt;
    private PreparedStatement purgeStmt;

    public DeathDatabase(AnarchyCombatLog plugin) {
        this.plugin = plugin;
    }

    public void start() {
        executor.execute(this::open);
    }

    public void shutdown() {
        executor.execute(this::close);
        executor.shutdown();
        try {
            executor.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    public void run(Runnable task) {
        if (executor.isShutdown()) {
            return;
        }
        executor.execute(task);
    }

    public CompletableFuture<List<DeathRow>> list(String playerName, int limit, int offset) {
        CompletableFuture<List<DeathRow>> future = new CompletableFuture<>();
        run(() -> {
            try {
                future.complete(queryList(playerName, limit, offset));
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    public CompletableFuture<DeathDetail> detail(long id) {
        CompletableFuture<DeathDetail> future = new CompletableFuture<>();
        run(() -> {
            try {
                future.complete(queryDetail(id));
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    public CompletableFuture<BackTarget> latest(UUID playerId, long since) {
        CompletableFuture<BackTarget> future = new CompletableFuture<>();
        run(() -> {
            try {
                future.complete(queryLatest(playerId, since));
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    public CompletableFuture<Boolean> delete(long id) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        run(() -> {
            try {
                if (deleteStmt == null) {
                    future.complete(false);
                    return;
                }
                deleteStmt.setLong(1, id);
                future.complete(deleteStmt.executeUpdate() > 0);
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    public void purgeOlderThan(long cutoff) {
        run(() -> {
            try {
                if (purgeStmt == null) {
                    return;
                }
                purgeStmt.setLong(1, cutoff);
                purgeStmt.executeUpdate();
                try (Statement statement = connection.createStatement()) {
                    statement.execute("PRAGMA incremental_vacuum(8)");
                } catch (SQLException ignored) {
                }
            } catch (SQLException e) {
                plugin.getLogger().warning("Falha ao limpar mortes antigas: " + e.getMessage());
            }
        });
    }

    public long insertNow(NewDeath death, Double safeX, Double safeY, Double safeZ, float safeYaw) throws SQLException {
        if (insertStmt == null) {
            return 0L;
        }
        insertStmt.setBytes(1, uuidBytes(death.playerId));
        insertStmt.setString(2, death.playerName);
        insertStmt.setString(3, death.world);
        insertStmt.setDouble(4, death.x);
        insertStmt.setDouble(5, death.y);
        insertStmt.setDouble(6, death.z);
        insertStmt.setFloat(7, death.yaw);
        insertStmt.setFloat(8, death.pitch);
        if (death.killerId == null) {
            insertStmt.setNull(9, Types.BLOB);
            insertStmt.setNull(10, Types.VARCHAR);
        } else {
            insertStmt.setBytes(9, uuidBytes(death.killerId));
            insertStmt.setString(10, death.killerName);
        }
        insertStmt.setString(11, death.cause == null ? "" : death.cause);
        insertStmt.setInt(12, death.pvp ? 1 : 0);
        insertStmt.setInt(13, death.inCombat ? 1 : 0);
        insertStmt.setLong(14, death.createdAt);
        if (safeX == null || safeY == null || safeZ == null) {
            insertStmt.setNull(15, Types.REAL);
            insertStmt.setNull(16, Types.REAL);
            insertStmt.setNull(17, Types.REAL);
            insertStmt.setNull(18, Types.REAL);
        } else {
            insertStmt.setDouble(15, safeX);
            insertStmt.setDouble(16, safeY);
            insertStmt.setDouble(17, safeZ);
            insertStmt.setFloat(18, safeYaw);
        }
        insertStmt.setBytes(19, death.inventory == null ? new byte[] {1, 0, 0} : death.inventory);
        insertStmt.executeUpdate();
        try (ResultSet keys = insertStmt.getGeneratedKeys()) {
            return keys.next() ? keys.getLong(1) : 0L;
        }
    }

    public void updateSafeNow(long id, double x, double y, double z, float yaw) throws SQLException {
        if (updateSafeStmt == null || id <= 0L) {
            return;
        }
        updateSafeStmt.setDouble(1, x);
        updateSafeStmt.setDouble(2, y);
        updateSafeStmt.setDouble(3, z);
        updateSafeStmt.setFloat(4, yaw);
        updateSafeStmt.setLong(5, id);
        updateSafeStmt.executeUpdate();
    }

    private void open() {
        try {
            Class.forName("org.sqlite.JDBC");
            File folder = plugin.getDataFolder();
            if (!folder.exists() && !folder.mkdirs()) {
                plugin.getLogger().severe("Não foi possível criar a pasta do plugin.");
                return;
            }
            File file = new File(folder, "deaths.db");
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA synchronous=NORMAL");
                statement.execute("PRAGMA temp_store=MEMORY");
                statement.execute("PRAGMA cache_size=-1024");
                statement.execute("PRAGMA mmap_size=8388608");
                statement.execute("PRAGMA busy_timeout=1000");
                statement.execute("PRAGMA auto_vacuum=INCREMENTAL");
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS deaths (
                          id INTEGER PRIMARY KEY,
                          player_uuid BLOB NOT NULL,
                          player_name TEXT NOT NULL,
                          world TEXT NOT NULL,
                          x REAL NOT NULL,
                          y REAL NOT NULL,
                          z REAL NOT NULL,
                          yaw REAL NOT NULL,
                          pitch REAL NOT NULL,
                          killer_uuid BLOB,
                          killer_name TEXT,
                          cause TEXT NOT NULL,
                          pvp INTEGER NOT NULL,
                          in_combat INTEGER NOT NULL,
                          created_at INTEGER NOT NULL,
                          safe_x REAL,
                          safe_y REAL,
                          safe_z REAL,
                          safe_yaw REAL,
                          inventory BLOB NOT NULL
                        )
                        """);
                statement.execute("CREATE INDEX IF NOT EXISTS idx_deaths_time ON deaths(created_at)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_deaths_player_time ON deaths(player_uuid, created_at DESC)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_deaths_name_time ON deaths(player_name COLLATE NOCASE, created_at DESC)");
            }
            insertStmt = connection.prepareStatement("""
                    INSERT INTO deaths (
                      player_uuid, player_name, world, x, y, z, yaw, pitch,
                      killer_uuid, killer_name, cause, pvp, in_combat, created_at,
                      safe_x, safe_y, safe_z, safe_yaw, inventory
                    ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            updateSafeStmt = connection.prepareStatement(
                    "UPDATE deaths SET safe_x=?, safe_y=?, safe_z=?, safe_yaw=? WHERE id=?");
            listStmt = connection.prepareStatement("""
                    SELECT id, player_uuid, player_name, world, x, y, z, killer_name, cause, created_at
                    FROM deaths ORDER BY created_at DESC LIMIT ? OFFSET ?
                    """);
            listPlayerStmt = connection.prepareStatement("""
                    SELECT id, player_uuid, player_name, world, x, y, z, killer_name, cause, created_at
                    FROM deaths WHERE player_name = ? COLLATE NOCASE
                    ORDER BY created_at DESC LIMIT ? OFFSET ?
                    """);
            detailStmt = connection.prepareStatement("""
                    SELECT player_uuid, player_name, world, x, y, z, killer_name, cause, created_at, inventory
                    FROM deaths WHERE id=?
                    """);
            deleteStmt = connection.prepareStatement("DELETE FROM deaths WHERE id=?");
            latestStmt = connection.prepareStatement("""
                    SELECT id, world, x, y, z, safe_x, safe_y, safe_z, safe_yaw, created_at, pvp, in_combat
                    FROM deaths WHERE player_uuid=? AND created_at>=?
                    ORDER BY created_at DESC LIMIT 1
                    """);
            purgeStmt = connection.prepareStatement("DELETE FROM deaths WHERE created_at<?");
        } catch (Exception e) {
            plugin.getLogger().severe("Falha ao abrir o log de mortes: " + e.getMessage());
            close();
        }
    }

    private List<DeathRow> queryList(String playerName, int limit, int offset) throws SQLException {
        List<DeathRow> rows = new ArrayList<>();
        PreparedStatement statement = playerName == null || playerName.isEmpty() ? listStmt : listPlayerStmt;
        if (statement == null) {
            return rows;
        }
        int index = 1;
        if (statement == listPlayerStmt) {
            statement.setString(index++, playerName);
        }
        statement.setInt(index++, limit);
        statement.setInt(index, offset);
        try (ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                rows.add(new DeathRow(
                        result.getLong("id"),
                        uuid(result.getBytes("player_uuid")),
                        result.getString("player_name"),
                        result.getString("world"),
                        result.getDouble("x"),
                        result.getDouble("y"),
                        result.getDouble("z"),
                        result.getString("killer_name"),
                        result.getString("cause"),
                        result.getLong("created_at")
                ));
            }
        }
        return rows;
    }

    private DeathDetail queryDetail(long id) throws SQLException {
        if (detailStmt == null) {
            return null;
        }
        detailStmt.setLong(1, id);
        try (ResultSet result = detailStmt.executeQuery()) {
            if (!result.next()) {
                return null;
            }
            return new DeathDetail(
                    id,
                    uuid(result.getBytes("player_uuid")),
                    result.getString("player_name"),
                    result.getString("world"),
                    result.getDouble("x"),
                    result.getDouble("y"),
                    result.getDouble("z"),
                    result.getString("killer_name"),
                    result.getString("cause"),
                    result.getLong("created_at"),
                    result.getBytes("inventory")
            );
        }
    }

    private BackTarget queryLatest(UUID playerId, long since) throws SQLException {
        if (latestStmt == null) {
            return null;
        }
        latestStmt.setBytes(1, uuidBytes(playerId));
        latestStmt.setLong(2, since);
        try (ResultSet result = latestStmt.executeQuery()) {
            if (!result.next()) {
                return null;
            }
            Double safeX = result.getObject("safe_x") == null ? null : result.getDouble("safe_x");
            Double safeY = result.getObject("safe_y") == null ? null : result.getDouble("safe_y");
            Double safeZ = result.getObject("safe_z") == null ? null : result.getDouble("safe_z");
            float yaw = result.getObject("safe_yaw") == null ? 0f : result.getFloat("safe_yaw");
            return new BackTarget(
                    result.getLong("id"),
                    result.getString("world"),
                    result.getDouble("x"),
                    result.getDouble("y"),
                    result.getDouble("z"),
                    safeX,
                    safeY,
                    safeZ,
                    yaw,
                    result.getLong("created_at"),
                    result.getInt("pvp") == 1,
                    result.getInt("in_combat") == 1
            );
        }
    }

    private void close() {
        closeQuiet(purgeStmt);
        closeQuiet(latestStmt);
        closeQuiet(deleteStmt);
        closeQuiet(detailStmt);
        closeQuiet(listPlayerStmt);
        closeQuiet(listStmt);
        closeQuiet(updateSafeStmt);
        closeQuiet(insertStmt);
        closeQuiet(connection);
        purgeStmt = null;
        latestStmt = null;
        deleteStmt = null;
        detailStmt = null;
        listPlayerStmt = null;
        listStmt = null;
        updateSafeStmt = null;
        insertStmt = null;
        connection = null;
    }

    private static void closeQuiet(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }

    static byte[] uuidBytes(UUID uuid) {
        byte[] bytes = new byte[16];
        ByteBuffer.wrap(bytes).putLong(uuid.getMostSignificantBits()).putLong(uuid.getLeastSignificantBits());
        return bytes;
    }

    private static UUID uuid(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
