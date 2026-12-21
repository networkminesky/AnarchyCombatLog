package anarchy.minesky.combatlog.manager;

import java.util.UUID;

public class CombatTag {
    private final UUID opponentUuid;
    private final String opponentName;
    private UUID lastAttackerUuid;
    private String lastAttackerName;
    private long expireTimeMillis;

    public CombatTag(UUID opponentUuid, String opponentName, long expireTimeMillis) {
        this.opponentUuid = opponentUuid;
        this.opponentName = opponentName;
        this.expireTimeMillis = expireTimeMillis;
        this.lastAttackerUuid = opponentUuid;
        this.lastAttackerName = opponentName;
    }

    public UUID getOpponentUuid() { return opponentUuid; }
    public String getOpponentName() { return opponentName; }
    public UUID getLastAttackerUuid() { return lastAttackerUuid; }
    public String getLastAttackerName() { return lastAttackerName; }
    public long getExpireTimeMillis() { return expireTimeMillis; }
    public void setExpireTimeMillis(long expireTimeMillis) { this.expireTimeMillis = expireTimeMillis; }

    public void recordPvpAttacker(UUID attackerUuid, String attackerName) {
        if (attackerUuid == null || attackerName == null || attackerName.isBlank()) {
            return;
        }
        this.lastAttackerUuid = attackerUuid;
        this.lastAttackerName = attackerName;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() >= expireTimeMillis;
    }

    public long getRemainingSeconds() {
        long diff = expireTimeMillis - System.currentTimeMillis();
        return Math.max(0, (diff + 999) / 1000);
    }
}