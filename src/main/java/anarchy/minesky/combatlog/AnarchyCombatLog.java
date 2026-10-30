package anarchy.minesky.combatlog;

import anarchy.minesky.combatlog.api.AnarchyCombatAPI;
import anarchy.minesky.combatlog.commands.CombatCommand;
import anarchy.minesky.combatlog.listeners.CombatListener;
import anarchy.minesky.combatlog.manager.CombatManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class AnarchyCombatLog extends JavaPlugin {

    private static AnarchyCombatLog instance;
    private CombatManager combatManager;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.combatManager = new CombatManager(this);

        getServer().getServicesManager().register(
                AnarchyCombatAPI.class,
                this.combatManager,
                this,
                ServicePriority.Normal
        );

        getServer().getPluginManager().registerEvents(new CombatListener(this, combatManager), this);

        CombatCommand commandExecutor = new CombatCommand(this);
        if (getCommand("anarchycombatlog") != null) {
            getCommand("anarchycombatlog").setExecutor(commandExecutor);
            getCommand("anarchycombatlog").setTabCompleter(commandExecutor);
        }

        getLogger().info("AnarchyCombatLog ativado com sucesso!");
    }

    @Override
    public void onDisable() {
        if (combatManager != null) {
            combatManager.shutdown();
        }
        getLogger().info("AnarchyCombatLog desativado.");
    }

    public static AnarchyCombatLog getInstance() {
        return instance;
    }

    public CombatManager getCombatManager() {
        return combatManager;
    }

    public static AnarchyCombatAPI getAPI() {
        return instance != null ? instance.combatManager : null;
    }
}