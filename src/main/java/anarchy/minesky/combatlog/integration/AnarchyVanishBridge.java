package anarchy.minesky.combatlog.integration;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Ponte opcional com AnarchyVanish sem carregar {@code VanishAPI} quando o plugin está ausente.
 */
public final class AnarchyVanishBridge {

    private static final String PLUGIN_NAME = "AnarchyVanish";
    private static final String API_CLASS = "anarchy.minesky.api.vanish.VanishAPI";

    private volatile Method isInvisible;
    private volatile boolean resolved;

    public boolean isVanished(Player player) {
        if (player == null) {
            return false;
        }
        Method method = resolve();
        if (method == null) {
            return false;
        }
        try {
            Object result = method.invoke(null, player);
            return result instanceof Boolean value && value;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public void reset() {
        isInvisible = null;
        resolved = false;
    }

    private Method resolve() {
        Method cached = isInvisible;
        if (resolved) {
            return cached;
        }
        synchronized (this) {
            if (resolved) {
                return isInvisible;
            }
            Plugin plugin = Bukkit.getPluginManager().getPlugin(PLUGIN_NAME);
            if (plugin == null || !plugin.isEnabled()) {
                resolved = true;
                return null;
            }
            try {
                ClassLoader loader = plugin.getClass().getClassLoader();
                Class<?> api = loader.loadClass(API_CLASS);
                isInvisible = api.getMethod("isInvisible", Player.class);
            } catch (Throwable ignored) {
                isInvisible = null;
            }
            resolved = true;
            return isInvisible;
        }
    }
}