package anarchy.minesky.combatlog;

import anarchy.minesky.combatlog.api.AnarchyCombatAPI;
import anarchy.minesky.combatlog.commands.BackCommand;
import anarchy.minesky.combatlog.commands.CombatCommand;
import anarchy.minesky.combatlog.commands.DeathLogCommand;
import anarchy.minesky.combatlog.deathlog.DeathLogListener;
import anarchy.minesky.combatlog.deathlog.DeathLogService;
import anarchy.minesky.combatlog.listeners.CombatListener;
import anarchy.minesky.combatlog.manager.CombatManager;
import anarchy.minesky.core.api.MineSkyAPI;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class AnarchyCombatLog extends JavaPlugin {

    private static AnarchyCombatLog instance;
    private CombatManager combatManager;
    private DeathLogService deathLog;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        if (!MineSkyAPI.isAvailable()) {
            getLogger().severe("AnarchyCore não está disponível.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.combatManager = new CombatManager(this);
        this.deathLog = new DeathLogService(this);
        this.deathLog.start();

        getServer().getServicesManager().register(
                AnarchyCombatAPI.class,
                this.combatManager,
                this,
                ServicePriority.Normal
        );

        getServer().getPluginManager().registerEvents(new CombatListener(this, combatManager), this);
        getServer().getPluginManager().registerEvents(new DeathLogListener(deathLog), this);
        getServer().getPluginManager().registerEvents(deathLog.menus(), this);

        CombatCommand commandExecutor = new CombatCommand(this);
        if (getCommand("anarchycombatlog") != null) {
            getCommand("anarchycombatlog").setExecutor(commandExecutor);
            getCommand("anarchycombatlog").setTabCompleter(commandExecutor);
        }
        PluginCommand deathCommand = getCommand("deathlog");
        if (deathCommand != null) {
            DeathLogCommand deathLogCommand = new DeathLogCommand(this, deathLog);
            deathCommand.setExecutor(deathLogCommand);
            deathCommand.setTabCompleter(deathLogCommand);
        }
        PluginCommand backCommand = getCommand("back");
        if (backCommand != null) {
            backCommand.setExecutor(new BackCommand(deathLog));
        }

        getLogger().info("AnarchyCombatLog ativado com sucesso!");
    }

    @Override
    public void onDisable() {
        if (deathLog != null) {
            deathLog.shutdown();
        }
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