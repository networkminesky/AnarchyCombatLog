package anarchy.minesky.combatlog.manager;

import java.util.UUID;

/**
 * Regras puras de combate (testáveis sem Bukkit).
 */
public final class CombatRules {

    private CombatRules() {
    }

    public static boolean shouldTagPlayers(boolean attackerVanished, boolean victimVanished) {
        return !attackerVanished && !victimVanished;
    }

    public static CombatQuitKiller resolveQuitKiller(CombatTag tag) {
        if (tag == null) {
            return CombatQuitKiller.none();
        }
        UUID lastAttacker = tag.getLastAttackerUuid();
        String lastName = tag.getLastAttackerName();
        if (lastAttacker != null && lastName != null && !lastName.isBlank()) {
            return new CombatQuitKiller(lastAttacker, lastName);
        }
        if (tag.getOpponentUuid() != null && tag.getOpponentName() != null && !tag.getOpponentName().isBlank()) {
            return new CombatQuitKiller(tag.getOpponentUuid(), tag.getOpponentName());
        }
        return CombatQuitKiller.none();
    }

    public record CombatQuitKiller(UUID killerId, String killerName) {
        public static CombatQuitKiller none() {
            return new CombatQuitKiller(null, null);
        }

        public boolean hasKiller() {
            return killerId != null && killerName != null && !killerName.isBlank();
        }
    }
}