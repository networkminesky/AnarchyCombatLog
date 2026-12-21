package anarchy.minesky.combatlog.manager;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatRulesTest {

    @Test
    void shouldNotTagWhenAnyPlayerVanished() {
        assertFalse(CombatRules.shouldTagPlayers(true, false));
        assertFalse(CombatRules.shouldTagPlayers(false, true));
        assertFalse(CombatRules.shouldTagPlayers(true, true));
        assertTrue(CombatRules.shouldTagPlayers(false, false));
    }

    @Test
    void resolvesQuitKillerFromLastPvpAttackerDespiteMobDamage() {
        UUID opponent = UUID.randomUUID();
        UUID lastPvp = UUID.randomUUID();
        CombatTag tag = new CombatTag(opponent, "Oponente", System.currentTimeMillis() + 60_000);
        tag.recordPvpAttacker(lastPvp, "PvPKiller");

        CombatRules.CombatQuitKiller killer = CombatRules.resolveQuitKiller(tag);
        assertTrue(killer.hasKiller());
        assertEquals(lastPvp, killer.killerId());
        assertEquals("PvPKiller", killer.killerName());
    }

    @Test
    void fallsBackToOpponentWhenNoLastAttackerRecorded() {
        UUID opponent = UUID.randomUUID();
        CombatTag tag = new CombatTag(opponent, "Rival", System.currentTimeMillis() + 60_000);
        tag.recordPvpAttacker(null, null);

        CombatRules.CombatQuitKiller killer = CombatRules.resolveQuitKiller(tag);
        assertEquals(opponent, killer.killerId());
        assertEquals("Rival", killer.killerName());
    }
}