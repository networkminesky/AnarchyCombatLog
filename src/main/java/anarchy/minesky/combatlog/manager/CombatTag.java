package anarchy.minesky.combatlog.manager;

import java.util.UUID;

public class CombatTag {
    private final UUID opponentUuid;
    private final String opponentName;
    private long expireTimeMillis;

    public CombatTag(UUID opponentUuid, String opponentName, long expireTimeMillis) {
        this.opponentUuid = opponentUuid;
        this.opponentName = opponentName;
        this.expireTimeMillis = expireTimeMillis;
    }

    public UUID getOpponentUuid() { return opponentUuid; }
    public String getOpponentName() { return opponentName; }
    public long getExpireTimeMillis() { return expireTimeMillis; }
    public void setExpireTimeMillis(long expireTimeMillis) { this.expireTimeMillis = expireTimeMillis; }

    public boolean isExpired() {
        return System.currentTimeMillis() >= expireTimeMillis;
    }

    public long getRemainingSeconds() {
        long diff = expireTimeMillis - System.currentTimeMillis();
        return Math.max(0, (diff + 999) / 1000);
    }
}