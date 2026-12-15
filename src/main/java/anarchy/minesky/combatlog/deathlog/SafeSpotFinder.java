package anarchy.minesky.combatlog.deathlog;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public final class SafeSpotFinder {

    public record Spot(double x, double y, double z, float yaw) {
    }

    public record Column(int x, int y, int z, double deathX, double deathZ, int minDistance) {
    }

    private static final Set<Material> DANGER = EnumSet.of(
            Material.LAVA,
            Material.FIRE,
            Material.SOUL_FIRE,
            Material.MAGMA_BLOCK,
            Material.CACTUS,
            Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE,
            Material.SWEET_BERRY_BUSH,
            Material.WITHER_ROSE,
            Material.POWDER_SNOW,
            Material.POINTED_DRIPSTONE,
            Material.END_PORTAL,
            Material.NETHER_PORTAL
    );

    private SafeSpotFinder() {
    }

    public static Spot searchHere(Location death, int radius, int minDistance, int attempts, int vertical) {
        World world = death.getWorld();
        if (world == null) {
            return null;
        }
        int tries = Math.min(24, Math.max(1, attempts));
        int scan = Math.min(16, Math.max(1, vertical));
        int reach = Math.min(256, Math.max(0, radius));
        int minimum = reach <= 0 ? 0 : Math.min(reach, Math.max(0, minDistance));
        Border border = Border.of(world);
        int baseX = death.getBlockX();
        int baseY = death.getBlockY();
        int baseZ = death.getBlockZ();
        int used = 0;
        List<Integer> distances = new ArrayList<>();
        if (minimum > 0) {
            distances.add(minimum);
        }
        for (int distance : new int[] {0, 2, 5, 10, 18, Math.min(reach, 32), reach}) {
            if (distance >= minimum && distance <= reach && !distances.contains(distance)) {
                distances.add(distance);
            }
        }
        if (distances.isEmpty()) {
            distances.add(reach);
        }

        for (int distance : distances) {
            int steps = distance == 0 ? 1 : 8;
            for (int step = 0; step < steps && used < tries; step++) {
                used++;
                double angle = step * (Math.PI * 2.0 / steps);
                int x = baseX + (int) Math.round(Math.cos(angle) * distance);
                int z = baseZ + (int) Math.round(Math.sin(angle) * distance);
                if (!border.contains(x, z) || !Bukkit.isOwnedByCurrentRegion(world, x >> 4, z >> 4)) {
                    continue;
                }
                Spot spot = column(world, x, z, baseY, scan, death.getX(), death.getZ(), minimum);
                if (spot != null) {
                    return spot;
                }
            }
        }
        return null;
    }

    public static List<Column> collectOutside(Location death, int radius, int minDistance) {
        List<Column> columns = new ArrayList<>(3);
        World world = death.getWorld();
        if (world == null || radius <= 0) {
            return columns;
        }
        int reach = Math.min(256, radius);
        int minimum = Math.min(reach, Math.max(0, minDistance));
        double span = reach - minimum;
        Border border = Border.of(world);
        Set<Long> seen = new HashSet<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int baseX = death.getBlockX();
        int baseY = death.getBlockY();
        int baseZ = death.getBlockZ();
        for (int n = 0; n < 30 && columns.size() < 3; n++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = minimum + Math.sqrt(random.nextDouble()) * span;
            int x = baseX + (int) Math.round(Math.cos(angle) * dist);
            int z = baseZ + (int) Math.round(Math.sin(angle) * dist);
            if (!border.contains(x, z)) {
                continue;
            }
            int chunkX = x >> 4;
            int chunkZ = z >> 4;
            long key = (((long) chunkX) << 32) ^ (chunkZ & 0xffffffffL);
            if (!seen.add(key) || Bukkit.isOwnedByCurrentRegion(world, chunkX, chunkZ) || !world.isChunkLoaded(chunkX, chunkZ)) {
                continue;
            }
            columns.add(new Column(x, baseY, z, death.getX(), death.getZ(), minimum));
        }
        return columns;
    }

    public static void runColumns(Plugin plugin, World world, List<Column> columns, int vertical, Consumer<Spot> onSpot, Runnable onFinished) {
        int scan = Math.min(16, Math.max(1, vertical));
        for (Column column : columns) {
            int chunkX = column.x() >> 4;
            int chunkZ = column.z() >> 4;
            Bukkit.getRegionScheduler().execute(plugin, world, chunkX, chunkZ, () -> {
                try {
                    if (world.isChunkLoaded(chunkX, chunkZ)) {
                        Spot spot = column(world, column.x(), column.z(), column.y(), scan, column.deathX(), column.deathZ(), column.minDistance());
                        if (spot != null) {
                            onSpot.accept(spot);
                        }
                    }
                } finally {
                    onFinished.run();
                }
            });
        }
    }

    private static Spot column(World world, int x, int z, int baseY, int scan, double deathX, double deathZ, int minDistance) {
        int min = Math.max(world.getMinHeight() + 1, baseY - scan);
        int max = Math.min(world.getMaxHeight() - 2, baseY + scan);
        if (world.getEnvironment() == World.Environment.NETHER) {
            max = Math.min(max, 126);
        }
        for (int dy = 0; dy <= scan; dy++) {
            int down = baseY - dy;
            if (down >= min && down <= max) {
                Spot spot = check(world, x, down, z, deathX, deathZ, minDistance);
                if (spot != null) {
                    return spot;
                }
            }
            if (dy == 0) {
                continue;
            }
            int up = baseY + dy;
            if (up >= min && up <= max) {
                Spot spot = check(world, x, up, z, deathX, deathZ, minDistance);
                if (spot != null) {
                    return spot;
                }
            }
        }
        return null;
    }

    private static Spot check(World world, int x, int y, int z, double deathX, double deathZ, int minDistance) {
        if (world.getEnvironment() == World.Environment.NETHER && y >= 127) {
            return null;
        }
        double sx = x + 0.5;
        double sz = z + 0.5;
        if (minDistance > 0) {
            double dx = sx - deathX;
            double dz = sz - deathZ;
            if (dx * dx + dz * dz < (double) minDistance * minDistance) {
                return null;
            }
        }
        Material below = world.getBlockAt(x, y - 1, z).getType();
        if (!below.isSolid() || DANGER.contains(below)) {
            return null;
        }
        if (!canOccupy(world.getBlockAt(x, y, z).getType()) || !canOccupy(world.getBlockAt(x, y + 1, z).getType())) {
            return null;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-(deathX - sx), deathZ - sz));
        return new Spot(sx, y, sz, yaw);
    }

    private static boolean canOccupy(Material type) {
        if (type.isAir()) {
            return true;
        }
        if (DANGER.contains(type) || type == Material.WATER || type == Material.LAVA || type == Material.BUBBLE_COLUMN) {
            return false;
        }
        return !type.isSolid();
    }

    private record Border(double minX, double maxX, double minZ, double maxZ) {
        static Border of(World world) {
            WorldBorder border = world.getWorldBorder();
            Location center = border.getCenter();
            double half = border.getSize() / 2.0;
            return new Border(center.getX() - half, center.getX() + half, center.getZ() - half, center.getZ() + half);
        }

        boolean contains(int x, int z) {
            double cx = x + 0.5;
            double cz = z + 0.5;
            return cx >= minX && cx <= maxX && cz >= minZ && cz <= maxZ;
        }
    }
}
