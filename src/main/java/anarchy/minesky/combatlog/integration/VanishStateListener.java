package anarchy.minesky.combatlog.integration;

import anarchy.minesky.combatlog.manager.CombatManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Reage a {@code PlayerVanishStateChangeEvent} sem import estático (plugin opcional).
 */
public final class VanishStateListener implements Listener {

    private static final String EVENT_NAME = "anarchy.minesky.api.vanish.events.PlayerVanishStateChangeEvent";

    private final CombatManager combatManager;
    private final AnarchyVanishBridge vanish;

    public VanishStateListener(CombatManager combatManager, AnarchyVanishBridge vanish) {
        this.combatManager = combatManager;
        this.vanish = vanish;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPluginEvent(Event event) {
        if (!EVENT_NAME.equals(event.getClass().getName())) {
            return;
        }
        try {
            Method isVanishing = event.getClass().getMethod("isVanishing");
            Method getUuid = event.getClass().getMethod("getUUID");
            Object vanishing = isVanishing.invoke(event);
            if (!(vanishing instanceof Boolean value) || !value) {
                return;
            }
            Object uuidObj = getUuid.invoke(event);
            if (!(uuidObj instanceof UUID uuid)) {
                return;
            }
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                combatManager.clearCombatSilently(uuid);
                return;
            }
            if (vanish.isVanished(player)) {
                combatManager.clearCombatForVanish(player);
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }
}