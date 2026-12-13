package anarchy.minesky.combatlog.commands;

import anarchy.minesky.combatlog.deathlog.DeathLogService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class BackCommand implements CommandExecutor {

    private final DeathLogService service;

    public BackCommand(DeathLogService service) {
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Apenas jogadores podem usar este comando.");
            return true;
        }
        service.openBack(player);
        return true;
    }
}
