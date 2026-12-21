package anarchy.minesky.combatlog.manager;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.api.AnarchyCombatAPI;
import anarchy.minesky.combatlog.api.events.PlayerCombatTagEvent;
import anarchy.minesky.combatlog.api.events.PlayerCombatUntagEvent;
import anarchy.minesky.combatlog.integration.AnarchyTagsBridge;
import anarchy.minesky.combatlog.integration.AnarchyVanishBridge;
import anarchy.minesky.combatlog.util.FoliaLib;
import anarchy.minesky.combatlog.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CombatManager implements AnarchyCombatAPI {

    private final AnarchyCombatLog plugin;
    private final Map<UUID, CombatTag> combatMap = new ConcurrentHashMap<>();
    private final AnarchyVanishBridge vanishBridge;
    private final AnarchyTagsBridge tagsBridge;
    private FoliaLib.TaskCancellation taskHandle;

    public CombatManager(AnarchyCombatLog plugin, AnarchyVanishBridge vanishBridge, AnarchyTagsBridge tagsBridge) {
        this.plugin = plugin;
        this.vanishBridge = vanishBridge;
        this.tagsBridge = tagsBridge;
        startActionBarTask();
    }

    public AnarchyTagsBridge tagsBridge() {
        return tagsBridge;
    }

    public AnarchyVanishBridge vanishBridge() {
        return vanishBridge;
    }

    @Override
    public boolean isInCombat(UUID uuid) {
        CombatTag tag = combatMap.get(uuid);
        return tag != null && !tag.isExpired();
    }

    @Override
    public boolean isInCombat(Player player) {
        return player != null && isInCombat(player.getUniqueId());
    }

    @Override
    public long getRemainingTimeSeconds(UUID uuid) {
        CombatTag tag = combatMap.get(uuid);
        return tag != null ? tag.getRemainingSeconds() : 0;
    }

    @Override
    public Player getOpponent(UUID uuid) {
        CombatTag tag = combatMap.get(uuid);
        if (tag == null || tag.getOpponentUuid() == null) return null;
        return Bukkit.getPlayer(tag.getOpponentUuid());
    }

    public CombatTag getTag(UUID uuid) {
        return combatMap.get(uuid);
    }

    public void recordPvpHit(Player victim, Player attacker) {
        if (victim == null || attacker == null) {
            return;
        }
        if (!CombatRules.shouldTagPlayers(vanishBridge.isVanished(attacker), vanishBridge.isVanished(victim))) {
            clearCombatForVanish(victim);
            clearCombatForVanish(attacker);
            return;
        }
        tagPlayer(victim, attacker);
        tagPlayer(attacker, victim);
        CombatTag victimTag = combatMap.get(victim.getUniqueId());
        if (victimTag != null && !victimTag.isExpired()) {
            victimTag.recordPvpAttacker(attacker.getUniqueId(), attacker.getName());
        }
    }

    @Override
    public void tagPlayer(Player player, Player opponent) {
        if (player == null || !player.isOnline()) return;
        if (vanishBridge.isVanished(player)) {
            clearCombatForVanish(player);
            return;
        }
        if (opponent != null && vanishBridge.isVanished(opponent)) {
            return;
        }

        int duration = plugin.getConfig().getInt("combat-time", 15);
        PlayerCombatTagEvent event = new PlayerCombatTagEvent(player, opponent, duration);
        Bukkit.getPluginManager().callEvent(event);

        if (event.isCancelled()) return;

        long expireTime = System.currentTimeMillis() + (event.getDurationSeconds() * 1000L);
        UUID opponentUuid = (opponent != null) ? opponent.getUniqueId() : null;
        String opponentName = (opponent != null) ? opponent.getName() : "Desconhecido";

        combatMap.compute(player.getUniqueId(), (id, existing) -> {
            if (existing == null || existing.isExpired()) {
                return new CombatTag(opponentUuid, opponentName, expireTime);
            }
            existing.setExpireTimeMillis(expireTime);
            return existing;
        });
    }

    @Override
    public void untagPlayer(Player player) {
        if (player == null) return;
        removePlayer(player.getUniqueId(), PlayerCombatUntagEvent.UntagReason.PLUGIN);
    }

    public void clearCombatForVanish(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        CombatTag removed = combatMap.remove(uuid);
        if (removed != null && player.isOnline()) {
            Bukkit.getPluginManager().callEvent(new PlayerCombatUntagEvent(player, PlayerCombatUntagEvent.UntagReason.VANISH));
            player.sendActionBar(Component.empty());
        }
    }

    public void clearCombatSilently(UUID uuid) {
        combatMap.remove(uuid);
    }

    public void removePlayer(UUID uuid, PlayerCombatUntagEvent.UntagReason reason) {
        removePlayer(uuid, reason, null);
    }

    public void removePlayer(UUID uuid, PlayerCombatUntagEvent.UntagReason reason, Player killVictim) {
        CombatTag removed = combatMap.remove(uuid);
        if (removed != null) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                Bukkit.getPluginManager().callEvent(new PlayerCombatUntagEvent(player, reason));
                if (reason == PlayerCombatUntagEvent.UntagReason.EXPIRED) {
                    String msg = plugin.getConfig().getString("messages.actionbar-out-of-combat");
                    player.sendActionBar(MessageUtil.parse(msg, player, null));
                } else if (reason == PlayerCombatUntagEvent.UntagReason.KILL) {
                    String victimName = killVictim != null ? killVictim.getName() : removed.getOpponentName();
                    String victimUuid = killVictim != null
                            ? killVictim.getUniqueId().toString()
                            : (removed.getOpponentUuid() != null ? removed.getOpponentUuid().toString() : "");

                    String template = plugin.getConfig().getString(
                            "messages.actionbar-player-killed",
                            "&aEliminou {head:opponent} &f%opponent%"
                    );
                    String displayVictim = tagsBridge.effectiveName(
                            player.getUniqueId(),
                            killVictim != null ? killVictim.getUniqueId() : removed.getOpponentUuid(),
                            victimName
                    );
                    player.sendActionBar(MessageUtil.parse(
                            template,
                            player.getName(),
                            player.getUniqueId().toString(),
                            displayVictim,
                            victimUuid
                    ));
                } else if (reason == PlayerCombatUntagEvent.UntagReason.VANISH) {
                    player.sendActionBar(Component.empty());
                }
            }
        }
    }

    private void startActionBarTask() {
        this.taskHandle = FoliaLib.runRepeatingAsync(plugin, () -> {
            long now = System.currentTimeMillis();
            int totalDuration = plugin.getConfig().getInt("combat-time", 15);

            for (Map.Entry<UUID, CombatTag> entry : combatMap.entrySet()) {
                UUID uuid = entry.getKey();
                CombatTag tag = entry.getValue();
                Player player = Bukkit.getPlayer(uuid);

                if (player == null || !player.isOnline()) continue;

                if (vanishBridge.isVanished(player)) {
                    FoliaLib.runOnEntity(plugin, player, () -> clearCombatForVanish(player));
                    continue;
                }

                if (tag.isExpired()) {
                    FoliaLib.runOnEntity(plugin, player, () -> {
                        removePlayer(uuid, PlayerCombatUntagEvent.UntagReason.EXPIRED);
                    });
                    continue;
                }

                UUID opponentUuid = tag.getOpponentUuid();
                if (opponentUuid != null) {
                    Player opponent = Bukkit.getPlayer(opponentUuid);
                    if (opponent != null && vanishBridge.isVanished(opponent)) {
                        FoliaLib.runOnEntity(plugin, player, () -> clearCombatForVanish(player));
                        continue;
                    }
                }

                long remainingSeconds = tag.getRemainingSeconds();
                double remainingMillis = Math.max(0, tag.getExpireTimeMillis() - now);
                double progress = remainingMillis / (totalDuration * 1000.0);

                String progressBar = buildProgressBar(progress);
                String template = plugin.getConfig().getString(
                        "messages.actionbar-in-combat",
                        "&c&lCOMBATE &8[%bars%&8] &f%time%s &7(%opponent%)"
                );

                String processed = template
                        .replace("%bars%", progressBar)
                        .replace("%time%", String.valueOf(remainingSeconds));

                String opponentName = tagsBridge.effectiveName(
                        player.getUniqueId(),
                        opponentUuid,
                        tag.getOpponentName()
                );

                Component component = MessageUtil.parse(
                        processed,
                        player.getName(),
                        player.getUniqueId().toString(),
                        opponentName,
                        opponentUuid != null ? opponentUuid.toString() : ""
                );

                FoliaLib.runOnEntity(plugin, player, () -> player.sendActionBar(component));
            }
        }, 250L, 250L);
    }

    private String buildProgressBar(double progress) {
        int totalBars = plugin.getConfig().getInt("progress-bar.total-bars", 15);
        String symbol = plugin.getConfig().getString("progress-bar.symbol", "|");
        String activeColor = plugin.getConfig().getString("progress-bar.active-color", "&c");
        String inactiveColor = plugin.getConfig().getString("progress-bar.inactive-color", "&7");

        int activeBars = (int) Math.round(progress * totalBars);
        if (activeBars > totalBars) activeBars = totalBars;
        if (activeBars < 0) activeBars = 0;

        StringBuilder sb = new StringBuilder();
        sb.append(activeColor);
        for (int i = 0; i < activeBars; i++) sb.append(symbol);
        sb.append(inactiveColor);
        for (int i = activeBars; i < totalBars; i++) sb.append(symbol);

        return sb.toString();
    }

    public void shutdown() {
        if (taskHandle != null) taskHandle.cancel();
        combatMap.clear();
    }
}