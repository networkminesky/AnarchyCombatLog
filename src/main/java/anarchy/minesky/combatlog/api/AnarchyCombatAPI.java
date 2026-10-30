package anarchy.minesky.combatlog.api;

import org.bukkit.entity.Player;
import java.util.UUID;

public interface AnarchyCombatAPI {
    boolean isInCombat(UUID uuid);
    boolean isInCombat(Player player);
    long getRemainingTimeSeconds(UUID uuid);
    Player getOpponent(UUID uuid);
    void tagPlayer(Player player, Player opponent);
    void untagPlayer(Player player);
}
