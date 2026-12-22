package anarchy.minesky.combatlog.integration;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;

public final class PluginIntegrationListener implements Listener {

    private final AnarchyTagsBridge tags;
    private final AnarchyVanishBridge vanish;
    private final VanishStateEventRegistration vanishEvents;

    public PluginIntegrationListener(
            AnarchyTagsBridge tags,
            AnarchyVanishBridge vanish,
            VanishStateEventRegistration vanishEvents
    ) {
        this.tags = tags;
        this.vanish = vanish;
        this.vanishEvents = vanishEvents;
    }

    @EventHandler
    public void onEnable(PluginEnableEvent event) {
        String name = event.getPlugin().getName();
        if ("AnarchyTags".equalsIgnoreCase(name)) {
            tags.onPluginEnable();
        } else if ("AnarchyVanish".equalsIgnoreCase(name)) {
            vanish.reset();
            vanishEvents.onVanishPluginEnable();
        }
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if ("AnarchyTags".equalsIgnoreCase(event.getPlugin().getName())) {
            tags.onPluginDisable();
        } else if ("AnarchyVanish".equalsIgnoreCase(event.getPlugin().getName())) {
            vanishEvents.onVanishPluginDisable();
            vanish.reset();
        }
    }
}