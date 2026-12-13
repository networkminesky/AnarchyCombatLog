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
        public long createdAt;
        public byte[] inventory;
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
            long createdAt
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
            byte[] inventory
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
