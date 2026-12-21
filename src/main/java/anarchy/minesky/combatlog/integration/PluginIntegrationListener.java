package anarchy.minesky.combatlog.integration;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;

public final class PluginIntegrationListener implements Listener {

    private final AnarchyTagsBridge tags;
    private final AnarchyVanishBridge vanish;

    public PluginIntegrationListener(AnarchyTagsBridge tags, AnarchyVanishBridge vanish) {
        this.tags = tags;
        this.vanish = vanish;
    }

    @EventHandler
    public void onEnable(PluginEnableEvent event) {
        String name = event.getPlugin().getName();
        if ("AnarchyTags".equalsIgnoreCase(name)) {
            tags.onPluginEnable();
        } else if ("AnarchyVanish".equalsIgnoreCase(name)) {
            vanish.reset();
        }
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if ("AnarchyTags".equalsIgnoreCase(event.getPlugin().getName())) {
            tags.onPluginDisable();
        } else if ("AnarchyVanish".equalsIgnoreCase(event.getPlugin().getName())) {
            vanish.reset();
        }
    }
}