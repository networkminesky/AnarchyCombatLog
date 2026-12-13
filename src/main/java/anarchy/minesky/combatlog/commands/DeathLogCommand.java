package anarchy.minesky.combatlog.commands;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.deathlog.DeathLogService;
import anarchy.minesky.combatlog.deathlog.DeathModels.DeathRow;
import anarchy.minesky.combatlog.deathlog.Texts;
import anarchy.minesky.combatlog.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class DeathLogCommand implements CommandExecutor, TabCompleter {

    private final AnarchyCombatLog plugin;
    private final DeathLogService service;

    public DeathLogCommand(AnarchyCombatLog plugin, DeathLogService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("anarchycombatlog.deathlog")) {
            if (sender instanceof Player player) {
                Texts.feedback(player, service.text("death-log.messages.no-permission", "&cVocê não tem permissão para ver logs de morte."));
            } else {
                sender.sendMessage(MessageUtil.parse(service.text("death-log.messages.no-permission", "&cVocê não tem permissão para ver logs de morte.")));
            }
            return true;
        }
        String filter = args.length == 0 ? null : String.join(" ", args).trim();
        if (filter != null && filter.isEmpty()) {
            filter = null;
        }
        if (sender instanceof Player player) {
            service.menus().openList(player, filter, 0);
            return true;
        }
        final String name = filter;
        service.database().list(name, 10, 0).whenComplete((rows, error) ->
                Bukkit.getGlobalRegionScheduler().execute(plugin, () -> printConsole(sender, rows, error)));
        return true;
    }

    private void printConsole(CommandSender sender, List<DeathRow> rows, Throwable error) {
        if (error != null || rows == null || rows.isEmpty()) {
            sender.sendMessage(MessageUtil.parse(service.text("death-log.gui.empty-name", "&7Nenhuma morte")));
            return;
        }
        for (DeathRow row : rows) {
            sender.sendMessage(MessageUtil.parse("&7#" + row.id() + " &f" + row.playerName() + " &8" + row.world()
                    + " " + Texts.num(row.x()) + " " + Texts.num(row.y()) + " " + Texts.num(row.z())
                    + " &7" + service.formatTime(row.createdAt())));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("anarchycombatlog.deathlog") || args.length != 1) {
            return Collections.emptyList();
        }
        String prefix = args[0].toLowerCase();
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase().startsWith(prefix)) {
                names.add(player.getName());
            }
        }
        return names;
    }
}
