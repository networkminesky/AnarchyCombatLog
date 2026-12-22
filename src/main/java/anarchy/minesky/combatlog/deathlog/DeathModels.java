package anarchy.minesky.combatlog.deathlog;

import java.util.UUID;

public final class DeathModels {

    private DeathModels() {
    }

    public static final class NewDeath {
        public UUID playerId;
        public String playerName;
        public String world;
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public UUID killerId;
        public String killerName;
        public String cause;
        public boolean pvp;
        public boolean inCombat;
        public boolean combatLogQuit;
        public String combatOpponentName;
        public UUID combatOpponentId;
        public long createdAt;
        public byte[] inventory;
        public UUID dropSessionToken;
    }

    public record DeathRow(
            long id,
            UUID playerId,
            String playerName,
            String world,
            double x,
            double y,
            double z,
            String killerName,
            String cause,
            long createdAt,
            boolean inCombat,
            boolean combatLogQuit,
            String combatOpponentName,
            int pickedUpCount,
            String pickedUpSummary,
            boolean restored,
            String restoredBy
    ) {
    }

    public record DeathDetail(
            long id,
            UUID playerId,
            String playerName,
            String world,
            double x,
            double y,
            double z,
            String killerName,
            String cause,
            long createdAt,
            byte[] inventory,
            boolean inCombat,
            boolean combatLogQuit,
            String combatOpponentName,
            UUID combatOpponentId,
            int pickedUpCount,
            int destroyedCount,
            String pickedUpSummary,
            boolean restored,
            String restoredBy,
            long restoredAt
    ) {
    }

    public record PickedItemEntry(
            long id,
            long deathLogId,
            String pickerName,
            UUID pickerUuid,
            long pickedAt,
            int amount,
            byte[] itemBytes,
            String itemLabel
    ) {
    }

    public record BackTarget(
            long id,
            String world,
            double x,
            double y,
            double z,
            Double safeX,
            Double safeY,
            Double safeZ,
            float yaw,
            long createdAt,
            boolean pvp,
            boolean inCombat
    ) {
        public boolean hasSafe() {
            return safeX != null && safeY != null && safeZ != null;
        }

        public BackTarget withId(long newId) {
            return new BackTarget(newId, world, x, y, z, safeX, safeY, safeZ, yaw, createdAt, pvp, inCombat);
        }

        public BackTarget withSafe(double sx, double sy, double sz, float newYaw) {
            return new BackTarget(id, world, x, y, z, sx, sy, sz, newYaw, createdAt, pvp, inCombat);
        }
    }
}