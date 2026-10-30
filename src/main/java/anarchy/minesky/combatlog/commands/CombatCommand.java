package anarchy.minesky.combatlog.commands;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Collections;
import java.util.List;

public class CombatCommand implements CommandExecutor, TabCompleter {

    private final AnarchyCombatLog plugin;

    public CombatCommand(AnarchyCombatLog plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("anarchycombatlog.admin")) {
            sender.sendMessage(color(plugin.getConfig().getString("messages.no-permission")));
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            sender.sendMessage(color(plugin.getConfig().getString("messages.reload-success")));
            return true;
        }

        sender.sendMessage(ChatColor.RED + "Uso: /" + label + " reload");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("anarchycombatlog.admin")) {
            return Collections.singletonList("reload");
        }
        return Collections.emptyList();
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text != null ? text : "");
    }
}
