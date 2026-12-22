package anarchy.minesky.combatlog.deathlog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PickupQuantitiesTest {

    @Test
    void partialPickupUsesRemaining() {
        assertEquals(16, PickupQuantities.pickedAmount(64, 48));
        assertEquals(64, PickupQuantities.pickedAmount(64, 0));
        assertEquals(0, PickupQuantities.pickedAmount(64, 64));
    }
}