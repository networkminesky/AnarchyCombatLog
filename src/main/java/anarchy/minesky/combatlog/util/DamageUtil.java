package anarchy.minesky.combatlog.util;

import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;

public final class DamageUtil {

    private DamageUtil() {
    }

    public static Player attacker(Entity entity, Entity victim) {
        if (entity == null) {
            return null;
        }
        Player player = null;
        if (entity instanceof Player direct) {
            player = direct;
        } else if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            player = shooter;
        }
        if (player == null || (victim != null && player.getUniqueId().equals(victim.getUniqueId()))) {
            return null;
        }
        return player;
    }

    public static Player attacker(DamageSource source, Entity victim) {
        if (source == null) {
            return null;
        }
        Player player = attacker(source.getCausingEntity(), victim);
        if (player != null) {
            return player;
        }
        return attacker(source.getDirectEntity(), victim);
    }

    public static Player killer(Player victim, DamageSource source) {
        if (victim == null) {
            return null;
        }
        Player killer = victim.getKiller();
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            return killer;
        }
        return attacker(source, victim);
    }
}
