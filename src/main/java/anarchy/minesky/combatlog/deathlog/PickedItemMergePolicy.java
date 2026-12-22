package anarchy.minesky.combatlog.deathlog;

import java.util.Arrays;

/**
 * Limite e regras de agregação de registros por morte.
 */
public final class PickedItemMergePolicy {

    public static final int MAX_ROWS_PER_DEATH = 108;

    private PickedItemMergePolicy() {
    }

    public static boolean sameStack(byte[] left, byte[] right) {
        if (left == null || right == null) {
            return false;
        }
        return Arrays.equals(left, right);
    }

    public static boolean canInsertNewRow(int currentRows) {
        return currentRows < MAX_ROWS_PER_DEATH;
    }
}