package anarchy.minesky.combatlog.deathlog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PickedItemLabelTest {

    @Test
    void previewLineKeepsEnchantStyleName() {
        String line = PickedItemLabel.previewLine("1x §cLâmina do Void", "JogadorB");
        assertTrue(line.contains("JogadorB"));
        assertTrue(line.contains("Lâmina do Void"));
    }
}