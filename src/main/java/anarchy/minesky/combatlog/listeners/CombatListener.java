package anarchy.minesky.combatlog.listeners;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.api.events.PlayerCombatUntagEvent;
import anarchy.minesky.combatlog.manager.CombatManager;
import anarchy.minesky.combatlog.manager.CombatQuitDeathTracker;
import anarchy.minesky.combatlog.manager.CombatRules;
import anarchy.minesky.combatlog.manager.CombatTag;
import anarchy.minesky.combatlog.util.DamageUtil;
import anarchy.minesky.combatlog.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.UUID;

public class CombatListener implements Listener {

    private final AnarchyCombatLog plugin;
    private final CombatManager combatManager;
    private final CombatQuitDeathTracker quitDeathTracker;

    public CombatListener(
            AnarchyCombatLog plugin,
            CombatManager combatManager,
            CombatQuitDeathTracker quitDeathTracker
    ) {
        this.plugin = plugin;
        this.combatManager = combatManager;
        this.quitDeathTracker = quitDeathTracker;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;

        Player damager = DamageUtil.attacker(event.getDamager(), victim);
        if (damager == null) {
            damager = DamageUtil.attacker(event.getDamageSource(), victim);
        }

        if (damager == null) return;

        combatManager.recordPvpHit(victim, damager);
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

        if (!combatManager.isInCombat(player)) {
            return;
        }

        CombatTag tag = combatManager.getTag(player.getUniqueId());
        CombatRules.CombatQuitKiller killer = CombatRules.resolveQuitKiller(tag);

        if (killer.hasKiller()) {
            quitDeathTracker.register(new CombatQuitDeathTracker.PendingCombatQuitDeath(
                    player.getUniqueId(),
                    killer.killerId(),
                    killer.killerName()
            ));
            Player attacker = Bukkit.getPlayer(killer.killerId());
            if (attacker != null && attacker.isOnline()) {
                try {
                    player.setKiller(attacker);
                } catch (Throwable ignored) {
                }
            }
        } else {
            quitDeathTracker.register(new CombatQuitDeathTracker.PendingCombatQuitDeath(
                    player.getUniqueId(),
                    null,
                    null
            ));
        }

        forceKill(player, killer.killerId());

        String broadcastFormat = plugin.getConfig().getString("messages.quit-broadcast");
        if (broadcastFormat != null && !broadcastFormat.isEmpty()) {
            UUID opponentUuid = tag != null ? tag.getOpponentUuid() : null;
            String opponentName = tag != null ? tag.getOpponentName() : "Desconhecido";

            for (Player online : Bukkit.getOnlinePlayers()) {
                String maskedPlayer = combatManager.tagsBridge().effectiveName(
                        online.getUniqueId(),
                        player.getUniqueId(),
                        player.getName()
                );
                String maskedOpponent = combatManager.tagsBridge().effectiveName(
                        online.getUniqueId(),
                        opponentUuid,
                        opponentName
                );
                Component broadcastComponent = MessageUtil.parse(
                        broadcastFormat,
                        maskedPlayer,
                        player.getUniqueId().toString(),
                        maskedOpponent,
                        opponentUuid != null ? opponentUuid.toString() : ""
                );
                online.sendMessage(broadcastComponent);
            }

            String consolePlayer = combatManager.tagsBridge().effectiveNameBroadcast(player.getUniqueId(), player.getName());
            String consoleOpponent = combatManager.tagsBridge().effectiveNameBroadcast(opponentUuid, opponentName);
            Bukkit.getConsoleSender().sendMessage(MessageUtil.parse(
                    broadcastFormat,
                    consolePlayer,
                    player.getUniqueId().toString(),
                    consoleOpponent,
                    opponentUuid != null ? opponentUuid.toString() : ""
            ));
        }

        combatManager.removePlayer(player.getUniqueId(), PlayerCombatUntagEvent.UntagReason.QUIT);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombatQuitDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        CombatQuitDeathTracker.PendingCombatQuitDeath pending = quitDeathTracker.peek(victim.getUniqueId());
        if (pending == null) {
            return;
        }

        if (pending.killerId() != null) {
            Player killerPlayer = Bukkit.getPlayer(pending.killerId());
            if (killerPlayer != null && killerPlayer.isOnline()) {
                try {
                    victim.setKiller(killerPlayer);
                } catch (Throwable ignored) {
                }
            }
        }

        String victimName = combatManager.tagsBridge().effectiveNameBroadcast(victim.getUniqueId(), victim.getName());
        String killerName = pending.killerName();
        if (killerName != null && pending.killerId() != null) {
            killerName = combatManager.tagsBridge().effectiveNameBroadcast(pending.killerId(), killerName);
        }

        String template = plugin.getConfig().getString(
                "messages.combat-log-death",
                "&f%victim% &7morreu para &f%killer%"
        );
        String legacy = template
                .replace("%victim%", victimName)
                .replace("%killer%", killerName != null ? killerName : "&7desconhecido")
                .replace("%player%", victimName)
                .replace("%opponent%", killerName != null ? killerName : "desconhecido");
        event.deathMessage(MessageUtil.parse(legacy));

        quitDeathTracker.take(victim.getUniqueId());
    }

    private void forceKill(Player player, UUID killerId) {
        player.setInvulnerable(false);
        player.setNoDamageTicks(0);
        player.setAbsorptionAmount(0);

        Player killer = killerId != null ? Bukkit.getPlayer(killerId) : null;
        DamageSource.Builder sourceBuilder = DamageSource.builder(DamageType.PLAYER_ATTACK);
        if (killer != null) {
            sourceBuilder.withCausingEntity(killer).withDirectEntity(killer);
        }
        try {
            player.damage(1_000_000.0, sourceBuilder.build());
        } catch (Throwable ignored) {
            player.setHealth(0.0);
        }
        if (player.getHealth() > 0.0) {
            player.setHealth(0.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();

        if (combatManager.isInCombat(victim)) {
            combatManager.removePlayer(victim.getUniqueId(), PlayerCombatUntagEvent.UntagReason.DEATH);
        }

        Player killer = DamageUtil.killer(victim, event.getDamageSource());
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