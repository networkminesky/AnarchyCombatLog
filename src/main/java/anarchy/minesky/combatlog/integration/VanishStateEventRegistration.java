package anarchy.minesky.combatlog.integration;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;

public final class VanishStateEventRegistration {

    private static final String VANISH_PLUGIN = "AnarchyVanish";
    private static final String EVENT_CLASS = "anarchy.minesky.api.vanish.events.PlayerVanishStateChangeEvent";

    private final JavaPlugin plugin;
    private final VanishStateListener handler;
    private final Listener bukkitListener = new Listener() {};

    private Class<? extends Event> eventClass;
    private RegisteredListener registeredListener;

    public VanishStateEventRegistration(JavaPlugin plugin, VanishStateListener handler) {
        this.plugin = plugin;
        this.handler = handler;
    }

    public boolean register() {
        unregister();
        Plugin vanish = Bukkit.getPluginManager().getPlugin(VANISH_PLUGIN);
        if (vanish == null || !vanish.isEnabled()) {
            return false;
        }
        try {
            ClassLoader loader = vanish.getClass().getClassLoader();
            Class<?> loaded = loader.loadClass(EVENT_CLASS);
            if (!Event.class.isAssignableFrom(loaded)) {
                plugin.getLogger().warning("Evento do AnarchyVanish não estende org.bukkit.event.Event.");
                return false;
            }
            Method getHandlerList = loaded.getMethod("getHandlerList");
            if (!HandlerList.class.isAssignableFrom(getHandlerList.getReturnType())) {
                return false;
            }
            @SuppressWarnings("unchecked")
            Class<? extends Event> concrete = (Class<? extends Event>) loaded;
            EventExecutor executor = (listener, event) -> handler.onVanishStateChange(event);
            RegisteredListener registered = new RegisteredListener(
                    bukkitListener,
                    executor,
                    EventPriority.MONITOR,
                    plugin,
                    true
            );
            HandlerList handlerList = (HandlerList) getHandlerList.invoke(null);
            handlerList.register(registered);
            this.eventClass = concrete;
            this.registeredListener = registered;
            return true;
        } catch (Throwable error) {
            plugin.getLogger().warning("Não foi possível registrar PlayerVanishStateChangeEvent: " + error.getMessage());
            return false;
        }
    }

    public void unregister() {
        if (registeredListener == null || eventClass == null) {
            return;
        }
        try {
            Method getHandlerList = eventClass.getMethod("getHandlerList");
            HandlerList handlerList = (HandlerList) getHandlerList.invoke(null);
            handlerList.unregister(registeredListener);
        } catch (Throwable ignored) {
        } finally {
            registeredListener = null;
            eventClass = null;
        }
    }

    public void onVanishPluginEnable() {
        register();
    }

    public void onVanishPluginDisable() {
        unregister();
    }
}