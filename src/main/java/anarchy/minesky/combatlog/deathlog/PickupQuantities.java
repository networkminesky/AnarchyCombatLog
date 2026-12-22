package anarchy.minesky.combatlog.deathlog;

/**
 * Cálculo de quantidade efetivamente pega (testável sem eventos Bukkit).
 */
public final class PickupQuantities {

    private PickupQuantities() {
    }

  /** {@code picked = stackAmount - remainingOnGround} (ex.: 64 no chão, 48 restam → 16 pegos). */
    public static int pickedAmount(int stackAmount, int remainingOnGround) {
        if (stackAmount <= 0) {
            return 0;
        }
        int remaining = Math.max(0, remainingOnGround);
        return Math.max(0, stackAmount - remaining);
    }
}