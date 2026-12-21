package anarchy.minesky.combatlog.deathlog;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Estado anti-dupe agregado (testável sem Bukkit).
 */
public final class DeathDupeState {

    private int pickedUpCount;
    private int destroyedCount;
    private final LinkedHashMap<String, Integer> pickedUpBy = new LinkedHashMap<>();
    private String restoredBy;
    private Long restoredAt;
    private volatile boolean restoring;

    public int pickedUpCount() {
        return pickedUpCount;
    }

    public int destroyedCount() {
        return destroyedCount;
    }

    public boolean alreadyRestored() {
        return restoredAt != null && restoredAt > 0L;
    }

    public String restoredBy() {
        return restoredBy;
    }

    public Long restoredAt() {
        return restoredAt;
    }

    public Map<String, Integer> pickedUpBy() {
        return Map.copyOf(pickedUpBy);
    }

    public synchronized void addPickup(String collector, int amount) {
        if (amount <= 0) {
            return;
        }
        String key = collector == null || collector.isBlank() ? "Desconhecido" : collector;
        pickedUpCount += amount;
        pickedUpBy.merge(key, amount, Integer::sum);
        trimCollectors();
    }

    public synchronized void addDestroyed(int amount) {
        if (amount > 0) {
            destroyedCount += amount;
        }
    }

    /**
     * @return {@code true} se esta chamada obteve o lock de restauração
     */
    public synchronized boolean tryBeginRestore(String staffName, long now) {
        if (restoring || alreadyRestored()) {
            return false;
        }
        restoring = true;
        restoredBy = staffName;
        restoredAt = now;
        return true;
    }

    public synchronized void cancelRestore() {
        restoring = false;
        restoredBy = null;
        restoredAt = null;
    }

    public synchronized void completeRestore(String staffName, long now) {
        restoring = false;
        restoredBy = staffName;
        restoredAt = now;
    }

    public synchronized void loadFromDatabase(int pickedUp, int destroyed, String pickedSummary, String staff, Long restoredEpoch) {
        pickedUpCount = Math.max(0, pickedUp);
        destroyedCount = Math.max(0, destroyed);
        pickedUpBy.clear();
        if (pickedSummary != null && !pickedSummary.isBlank()) {
            for (String part : pickedSummary.split(";")) {
                int eq = part.lastIndexOf('=');
                if (eq > 0) {
                    try {
                        pickedUpBy.put(part.substring(0, eq), Integer.parseInt(part.substring(eq + 1)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (restoredEpoch != null && restoredEpoch > 0L) {
            restoredBy = staff;
            restoredAt = restoredEpoch;
        }
    }

    public synchronized String summaryCollectors(int maxNames) {
        if (pickedUpBy.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<String, Integer> entry : pickedUpBy.entrySet()) {
            if (shown > 0) {
                sb.append(", ");
            }
            sb.append(entry.getKey()).append(" (").append(entry.getValue()).append(")");
            shown++;
            if (shown >= maxNames) {
                if (pickedUpBy.size() > maxNames) {
                    sb.append("…");
                }
                break;
            }
        }
        return sb.toString();
    }

    private void trimCollectors() {
        while (pickedUpBy.size() > 12) {
            String first = pickedUpBy.keySet().iterator().next();
            pickedUpBy.remove(first);
        }
    }
}