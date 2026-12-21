package anarchy.minesky.combatlog.manager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CombatQuitDeathTracker {

    public record PendingCombatQuitDeath(UUID victimId, UUID killerId, String killerName) {
    }

    private final Map<UUID, PendingCombatQuitDeath> pending = new ConcurrentHashMap<>();

    public void register(PendingCombatQuitDeath session) {
        if (session == null || session.victimId() == null) {
            return;
        }
        pending.put(session.victimId(), session);
    }

    public PendingCombatQuitDeath take(UUID victimId) {
        if (victimId == null) {
            return null;
        }
        return pending.remove(victimId);
    }

    public PendingCombatQuitDeath peek(UUID victimId) {
        return victimId == null ? null : pending.get(victimId);
    }

    public void clear() {
        pending.clear();
    }
}