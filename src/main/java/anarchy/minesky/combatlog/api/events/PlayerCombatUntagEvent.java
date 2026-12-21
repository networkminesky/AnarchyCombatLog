package anarchy.minesky.combatlog.api.events;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class PlayerCombatUntagEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final UntagReason reason;

    public enum UntagReason {
        EXPIRED, DEATH, QUIT, PLUGIN, KILL, VANISH
    }

    public PlayerCombatUntagEvent(Player player, UntagReason reason) {
        this.player = player;
        this.reason = reason;
    }

    public Player getPlayer() { return player; }
    public UntagReason getReason() { return reason; }

    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}