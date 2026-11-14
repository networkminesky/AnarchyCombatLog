package anarchy.minesky.combatlog.listeners;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.api.events.PlayerCombatUntagEvent;
import anarchy.minesky.combatlog.manager.CombatManager;
import anarchy.minesky.combatlog.manager.CombatTag;
import anarchy.minesky.combatlog.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;

public class CombatListener implements Listener {

    private final AnarchyCombatLog plugin;
    private final CombatManager combatManager;

    public CombatListener(AnarchyCombatLog plugin, CombatManager combatManager) {
        this.plugin = plugin;
        this.combatManager = combatManager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;

        Player damager = null;
        if (event.getDamager() instanceof Player directAttacker) {
            damager = directAttacker;
        } else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            damager = shooter;
        }

        if (damager == null || damager.equals(victim)) return;

        combatManager.tagPlayer(victim, damager);
        combatManager.tagPlayer(damager, victim);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();

        if (!combatManager.isInCombat(player)) return;
        if (player.hasPermission("anarchycombatlog.bypass")) return;

        String raw = event.getMessage();
        if (raw.startsWith("/")) {
            raw = raw.substring(1);
        }

        String rawCommand = raw.trim().toLowerCase();
        String commandRoot = rawCommand.split(" ")[0];

        if (commandRoot.contains(":")) {
            commandRoot = commandRoot.substring(commandRoot.indexOf(":") + 1);
        }

        List<String> blocked = plugin.getConfig().getStringList("blocked-commands");

        for (String cmd : blocked) {
            if (cmd.equalsIgnoreCase(commandRoot)) {
                event.setCancelled(true);
                String msg = plugin.getConfig().getString(
                        "messages.chat-command-blocked",
                        plugin.getConfig().getString("messages.actionbar-command-blocked", "&cVocê não pode usar comandos durante o combate!")
                );
                player.sendMessage(MessageUtil.parse(msg, player, null));
                playBlockedSound(player);
                return;
            }
        }
    }

    private void playBlockedSound(Player player) {
        if (!plugin.getConfig().getBoolean("sound.command-blocked.enabled", true)) {
            return;
        }

        String soundName = plugin.getConfig().getString("sound.command-blocked.sound", "ENTITY_VILLAGER_NO");
        float volume = (float) plugin.getConfig().getDouble("sound.command-blocked.volume", 1.0);
        float pitch = (float) plugin.getConfig().getDouble("sound.command-blocked.pitch", 1.0);

        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase());
            player.playSound(player.getLocation(), sound, volume, pitch);
        } catch (IllegalArgumentException e) {
            try {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, volume, pitch);
            } catch (Exception ignored) {}
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        if (combatManager.isInCombat(player)) {
            CombatTag tag = combatManager.getTag(player.getUniqueId());

            player.setHealth(0.0);

            String broadcastFormat = plugin.getConfig().getString("messages.quit-broadcast");
            if (broadcastFormat != null && !broadcastFormat.isEmpty()) {
                String opponentName = (tag != null) ? tag.getOpponentName() : "Desconhecido";
                String opponentUuid = (tag != null && tag.getOpponentUuid() != null) ? tag.getOpponentUuid().toString() : "";

                Component broadcastComponent = MessageUtil.parse(
                        broadcastFormat,
                        player.getName(),
                        player.getUniqueId().toString(),
                        opponentName,
                        opponentUuid
                );

                for (Player online : Bukkit.getOnlinePlayers()) {
                    online.sendMessage(broadcastComponent);
                }
                Bukkit.getConsoleSender().sendMessage(broadcastComponent);
            }

            combatManager.removePlayer(player.getUniqueId(), PlayerCombatUntagEvent.UntagReason.QUIT);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();

        if (combatManager.isInCombat(victim)) {
            combatManager.removePlayer(victim.getUniqueId(), PlayerCombatUntagEvent.UntagReason.DEATH);
        }

        Player killer = victim.getKiller();
        if (killer == null || !combatManager.isInCombat(killer)) {
            return;
        }

        CombatTag killerTag = combatManager.getTag(killer.getUniqueId());
        if (killerTag == null || killerTag.getOpponentUuid() == null) {
            return;
        }

        if (killerTag.getOpponentUuid().equals(victim.getUniqueId())) {
            combatManager.removePlayer(killer.getUniqueId(), PlayerCombatUntagEvent.UntagReason.KILL, victim);
        }
    }
}