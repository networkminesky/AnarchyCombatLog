package anarchy.minesky.combatlog.deathlog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathDupeStateTest {

    @Test
    void tracksPickupsAndBlocksDoubleRestore() {
        DeathDupeState state = new DeathDupeState();
        state.addPickup("PlayerA", 16);
        state.addPickup("Hopper", 8);

        assertEquals(24, state.pickedUpCount());
        assertTrue(state.summaryCollectors(5).contains("PlayerA"));

        assertTrue(state.tryBeginRestore("Staff1", 100L));
        assertFalse(state.tryBeginRestore("Staff2", 200L));
        assertTrue(state.alreadyRestored());

        state.completeRestore("Staff1", 100L);
        assertEquals("Staff1", state.restoredBy());
    }

    @Test
    void cancelRestoreAllowsRetry() {
        DeathDupeState state = new DeathDupeState();
        assertTrue(state.tryBeginRestore("Staff", 1L));
        state.cancelRestore();
        assertFalse(state.alreadyRestored());
        assertTrue(state.tryBeginRestore("Staff", 2L));
    }
}