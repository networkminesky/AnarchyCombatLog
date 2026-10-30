package anarchy.minesky.combatlog.api.events;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class PlayerCombatTagEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private boolean cancelled;
    private final Player player;
    private final Player opponent;
    private int durationSeconds;

    public PlayerCombatTagEvent(Player player, Player opponent, int durationSeconds) {
        this.player = player;
        this.opponent = opponent;
        this.durationSeconds = durationSeconds;
    }

    public Player getPlayer() { return player; }
    public Player getOpponent() { return opponent; }
    public int getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(int durationSeconds) { this.durationSeconds = durationSeconds; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}