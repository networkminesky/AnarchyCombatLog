package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DeathDropTracker implements Listener {

    private static final long MATCH_WINDOW_MS = 5_000L;
    private static final double MATCH_RADIUS_SQ = 4.0 * 4.0;

    private final AnarchyCombatLog plugin;
    private final DeathDatabase database;
    private final NamespacedKey deathLogKey;
    private final Map<UUID, DropSession> sessionsByToken = new ConcurrentHashMap<>();
    private final Map<Long, DeathDupeState> statesByDeathId = new ConcurrentHashMap<>();

    public DeathDropTracker(AnarchyCombatLog plugin, DeathDatabase database) {
        this.plugin = plugin;
        this.database = database;
        this.deathLogKey = new NamespacedKey(plugin, "death_log_id");
    }

    public UUID beginSession(World world, Location location) {
        if (world == null || location == null) {
            return null;
        }
        DropSession session = new DropSession(UUID.randomUUID(), world.getUID(), location.getX(), location.getY(), location.getZ(), System.currentTimeMillis());
        sessionsByToken.put(session.token(), session);
        evictOldSessions();
        return session.token();
    }

    public void bindDeathLogId(UUID sessionToken, long deathLogId) {
        if (sessionToken == null || deathLogId <= 0L) {
            return;
        }
        DropSession session = sessionsByToken.get(sessionToken);
        if (session != null) {
            session.deathLogId = deathLogId;
        }
        statesByDeathId.computeIfAbsent(deathLogId, ignored -> new DeathDupeState());
    }

    public DeathDupeState state(long deathLogId) {
        return statesByDeathId.computeIfAbsent(deathLogId, ignored -> new DeathDupeState());
    }

    public void hydrate(long deathLogId, int pickedUp, int destroyed, String pickedSummary, String restoredBy, Long restoredAt) {
        DeathDupeState state = statesByDeathId.computeIfAbsent(deathLogId, ignored -> new DeathDupeState());
        state.loadFromDatabase(pickedUp, destroyed, pickedSummary, restoredBy, restoredAt);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item itemEntity = event.getEntity();
        Location loc = itemEntity.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (DropSession session : sessionsByToken.values()) {
            if (session.deathLogId <= 0L) {
                continue;
            }
            if (!session.matches(world.getUID(), loc, now)) {
                continue;
            }
            tag(itemEntity, session.deathLogId);
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        handlePickup(event.getItem(), event.getEntity() instanceof org.bukkit.entity.Player player ? player.getName() : event.getEntity().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHopperPickup(InventoryPickupItemEvent event) {
        handlePickup(event.getItem(), "Funil/Hopper");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemDespawn(ItemDespawnEvent event) {
        handleLoss(event.getEntity(), "despawn");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Item item)) {
            return;
        }
        if (!item.getPersistentDataContainer().has(deathLogKey, PersistentDataType.LONG)) {
            return;
        }
        if (event.getFinalDamage() >= item.getHealth() || item.getHealth() - event.getFinalDamage() <= 0.0) {
            handleLoss(item, "destruído");
        }
    }

    private void handlePickup(Item itemEntity, String collector) {
        Long deathLogId = readDeathLogId(itemEntity);
        if (deathLogId == null) {
            return;
        }
        int amount = itemEntity.getItemStack().getAmount();
        DeathDupeState state = state(deathLogId);
        state.addPickup(collector, amount);
        database.recordPickupAsync(deathLogId, amount, collector, state);
        clearTag(itemEntity);
    }

    private void handleLoss(Item itemEntity, String reason) {
        Long deathLogId = readDeathLogId(itemEntity);
        if (deathLogId == null) {
            return;
        }
        int amount = itemEntity.getItemStack().getAmount();
        DeathDupeState state = state(deathLogId);
        state.addDestroyed(amount);
        database.recordDestroyedAsync(deathLogId, amount, state);
        clearTag(itemEntity);
    }

    private Long readDeathLogId(Item item) {
        if (!item.getPersistentDataContainer().has(deathLogKey, PersistentDataType.LONG)) {
            return null;
        }
        return item.getPersistentDataContainer().get(deathLogKey, PersistentDataType.LONG);
    }

    private void tag(Item item, long deathLogId) {
        item.getPersistentDataContainer().set(deathLogKey, PersistentDataType.LONG, deathLogId);
    }

    private void clearTag(Item item) {
        item.getPersistentDataContainer().remove(deathLogKey);
    }

    private void evictOldSessions() {
        long cutoff = System.currentTimeMillis() - MATCH_WINDOW_MS * 4;
        Iterator<Map.Entry<UUID, DropSession>> iterator = sessionsByToken.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, DropSession> entry = iterator.next();
            if (entry.getValue().createdAt() < cutoff) {
                iterator.remove();
            }
        }
    }

    private static final class DropSession {
        private final UUID token;
        private final UUID worldId;
        private final double x;
        private final double y;
        private final double z;
        private final long createdAt;
        private volatile long deathLogId;

        private DropSession(UUID token, UUID worldId, double x, double y, double z, long createdAt) {
            this.token = token;
            this.worldId = worldId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.createdAt = createdAt;
        }

        UUID token() {
            return token;
        }

        long createdAt() {
            return createdAt;
        }

        boolean matches(UUID world, Location loc, long now) {
            if (!worldId.equals(world)) {
                return false;
            }
            if (now - createdAt > MATCH_WINDOW_MS) {
                return false;
            }
            double dx = loc.getX() - x;
            double dy = loc.getY() - y;
            double dz = loc.getZ() - z;
            return dx * dx + dy * dy + dz * dz <= MATCH_RADIUS_SQ;
        }
    }
}