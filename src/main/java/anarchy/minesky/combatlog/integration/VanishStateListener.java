package anarchy.minesky.combatlog.integration;

import anarchy.minesky.combatlog.manager.CombatManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Trata {@code PlayerVanishStateChangeEvent} sem import estático (plugin opcional).
 * Registro via {@link VanishStateEventRegistration}, não {@code @EventHandler}.
 */
public final class VanishStateListener {

    private final CombatManager combatManager;
    private final AnarchyVanishBridge vanish;

    public VanishStateListener(CombatManager combatManager, AnarchyVanishBridge vanish) {
        this.combatManager = combatManager;
        this.vanish = vanish;
    }

    public void onVanishStateChange(Object event) {
        if (event == null) {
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