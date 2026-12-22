package anarchy.minesky.combatlog;

import anarchy.minesky.combatlog.api.AnarchyCombatAPI;
import anarchy.minesky.combatlog.commands.BackCommand;
import anarchy.minesky.combatlog.commands.CombatCommand;
import anarchy.minesky.combatlog.commands.DeathLogCommand;
import anarchy.minesky.combatlog.deathlog.DeathDropTracker;
import anarchy.minesky.combatlog.deathlog.DeathLogListener;
import anarchy.minesky.combatlog.deathlog.DeathLogService;
import anarchy.minesky.combatlog.integration.AnarchyTagsBridge;
import anarchy.minesky.combatlog.integration.AnarchyVanishBridge;
import anarchy.minesky.combatlog.integration.PluginIntegrationListener;
import anarchy.minesky.combatlog.integration.VanishStateEventRegistration;
import anarchy.minesky.combatlog.integration.VanishStateListener;
import anarchy.minesky.combatlog.listeners.CombatListener;
import anarchy.minesky.combatlog.manager.CombatManager;
import anarchy.minesky.combatlog.manager.CombatQuitDeathTracker;
import anarchy.minesky.core.api.MineSkyAPI;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class AnarchyCombatLog extends JavaPlugin {

    private static AnarchyCombatLog instance;
    private CombatManager combatManager;
    private DeathLogService deathLog;
    private AnarchyTagsBridge tagsBridge;
    private AnarchyVanishBridge vanishBridge;
    private CombatQuitDeathTracker quitDeathTracker;
    private DeathDropTracker deathDropTracker;
    private VanishStateEventRegistration vanishStateEvents;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        if (!MineSkyAPI.isAvailable()) {
            getLogger().severe("AnarchyCore não está disponível.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.tagsBridge = new AnarchyTagsBridge(this);
        this.vanishBridge = new AnarchyVanishBridge();
        this.quitDeathTracker = new CombatQuitDeathTracker();
        this.combatManager = new CombatManager(this, vanishBridge, tagsBridge);
        this.deathLog = new DeathLogService(this);
        this.deathDropTracker = new DeathDropTracker(this, deathLog.database());
        deathLog.setDropTracker(deathDropTracker);
        this.deathLog.start();

        getServer().getServicesManager().register(
                AnarchyCombatAPI.class,
                this.combatManager,
                this,
                ServicePriority.Normal
        );

        getServer().getPluginManager().registerEvents(new CombatListener(this, combatManager, quitDeathTracker), this);
        getServer().getPluginManager().registerEvents(new DeathLogListener(deathLog, deathDropTracker), this);
        getServer().getPluginManager().registerEvents(deathLog.menus(), this);
        VanishStateListener vanishStateListener = new VanishStateListener(combatManager, vanishBridge);
        this.vanishStateEvents = new VanishStateEventRegistration(this, vanishStateListener);
        vanishStateEvents.register();
        getServer().getPluginManager().registerEvents(
                new PluginIntegrationListener(tagsBridge, vanishBridge, vanishStateEvents),
                this
        );
        getServer().getPluginManager().registerEvents(deathDropTracker, this);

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
        if (quitDeathTracker != null) {
            quitDeathTracker.clear();
        }
        if (vanishStateEvents != null) {
            vanishStateEvents.unregister();
        }
        getLogger().info("AnarchyCombatLog desativado.");
    }

    public static AnarchyCombatLog getInstance() {
        return instance;
    }

    public CombatManager getCombatManager() {
        return combatManager;
    }

    public CombatQuitDeathTracker getQuitDeathTracker() {
        return quitDeathTracker;
    }

    public DeathDropTracker getDeathDropTracker() {
        return deathDropTracker;
    }

    public static AnarchyCombatAPI getAPI() {
        return instance != null ? instance.combatManager : null;
    }
}