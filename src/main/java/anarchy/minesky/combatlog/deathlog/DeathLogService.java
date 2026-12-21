package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.deathlog.DeathModels.BackTarget;
import anarchy.minesky.combatlog.deathlog.DeathModels.DeathDetail;
import anarchy.minesky.combatlog.deathlog.DeathModels.NewDeath;
import anarchy.minesky.combatlog.deathlog.SafeSpotFinder.Spot;
import anarchy.minesky.combatlog.manager.CombatQuitDeathTracker;
import anarchy.minesky.combatlog.manager.CombatTag;
import anarchy.minesky.combatlog.util.DamageUtil;
import anarchy.minesky.combatlog.util.FoliaLib;
import anarchy.minesky.combatlog.util.MessageUtil;
import anarchy.minesky.core.api.dialogapi.MineSkyDialog;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DeathLogService {

    private final AnarchyCombatLog plugin;
    private final DeathDatabase database;
    private final DeathMenus menus;
    private DeathDropTracker dropTracker;
    private final ConcurrentHashMap<UUID, Recent> recent = new ConcurrentHashMap<>();
    private FoliaLib.TaskCancellation purgeTask;
    private volatile DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());
    private volatile String timePattern = "dd/MM HH:mm";

    public DeathLogService(AnarchyCombatLog plugin) {
        this.plugin = plugin;
        this.database = new DeathDatabase(plugin);
        this.menus = new DeathMenus(plugin, this);
    }

    public void setDropTracker(DeathDropTracker dropTracker) {
        this.dropTracker = dropTracker;
    }

    public void start() {
        database.start();
        long minutes = Math.max(1, plugin.getConfig().getInt("death-log.purge-interval-minutes", 5));
        long interval = minutes * 60_000L;
        purgeTask = FoliaLib.runRepeatingAsync(plugin, this::purge, interval, interval);
    }

    public void shutdown() {
        if (purgeTask != null) {
            purgeTask.cancel();
        }
        database.shutdown();
        recent.clear();
    }

    public DeathMenus menus() {
        return menus;
    }

    public DeathDatabase database() {
        return database;
    }

    public boolean logEnabled() {
        return plugin.getConfig().getBoolean("death-log.enabled", true);
    }

    public boolean backEnabled() {
        return plugin.getConfig().getBoolean("back.enabled", true);
    }

    public void forget(UUID playerId) {
        recent.remove(playerId);
    }

    public void handleDeath(PlayerDeathEvent event) {
        if (!logEnabled()) {
            return;
        }
        Player victim = event.getEntity();
        CombatQuitDeathTracker.PendingCombatQuitDeath pendingQuit =
                plugin.getQuitDeathTracker().peek(victim.getUniqueId());
        Player killer = DamageUtil.killer(victim, event.getDamageSource());
        if (killer == null && pendingQuit != null && pendingQuit.killerId() != null) {
            killer = org.bukkit.Bukkit.getPlayer(pendingQuit.killerId());
        }
        boolean pvp = killer != null && !killer.getUniqueId().equals(victim.getUniqueId());
        CombatTag combatTag = plugin.getCombatManager().getTag(victim.getUniqueId());
        boolean inCombat = plugin.getCombatManager().isInCombat(victim)
                || pendingQuit != null
                || combatTag != null;
        boolean combatLogQuit = pendingQuit != null;
        boolean blocked = backEnabled() && denyPvp() && pvp;

        byte[] inventory;
        try {
            inventory = InventoryBlob.encode(victim.getInventory());
        } catch (Exception e) {
            inventory = new byte[] {1, 0, 0};
        }

        Location location = victim.getLocation();
        World world = location.getWorld();
        if (world == null) {
            return;
        }

        Spot spot = null;
        if (backEnabled() && !blocked) {
            spot = SafeSpotFinder.searchHere(location, radius(), minDistance(), attempts(), vertical());
        }

        java.util.UUID dropSession = null;
        if (dropTracker != null) {
            dropSession = dropTracker.beginSession(world, location);
        }

        NewDeath death = new NewDeath();
        death.playerId = victim.getUniqueId();
        death.playerName = victim.getName();
        death.world = world.getName();
        death.x = location.getX();
        death.y = location.getY();
        death.z = location.getZ();
        death.yaw = location.getYaw();
        death.pitch = location.getPitch();
        death.killerId = pvp ? killer.getUniqueId() : null;
        death.killerName = pvp ? killer.getName() : null;
        death.cause = cause(event);
        death.pvp = pvp;
        death.inCombat = inCombat;
        death.combatLogQuit = combatLogQuit;
        if (pendingQuit != null && pendingQuit.killerName() != null) {
            death.combatOpponentName = pendingQuit.killerName();
            death.combatOpponentId = pendingQuit.killerId();
        } else if (combatTag != null) {
            death.combatOpponentName = combatTag.getOpponentName();
            death.combatOpponentId = combatTag.getOpponentUuid();
        }
        death.createdAt = System.currentTimeMillis();
        death.inventory = inventory;
        death.dropSessionToken = dropSession;

        BackTarget target = new BackTarget(
                0L,
                death.world,
                death.x,
                death.y,
                death.z,
                spot == null ? null : spot.x(),
                spot == null ? null : spot.y(),
                spot == null ? null : spot.z(),
                spot == null ? 0f : spot.yaw(),
                death.createdAt,
                pvp,
                inCombat
        );
        Recent entry = new Recent(target);
        if (backEnabled()) {
            recent.put(victim.getUniqueId(), entry);
        }

        if (backEnabled() && !blocked && spot == null) {
            List<SafeSpotFinder.Column> columns = SafeSpotFinder.collectOutside(location, radius(), minDistance());
            if (!columns.isEmpty()) {
                entry.pending = true;
                entry.pendingTasks = columns.size();
                SafeSpotFinder.runColumns(plugin, world, columns, vertical(), found -> acceptSpot(entry, found), () -> finishSearch(entry));
            }
        }

        final NewDeath snapshot = death;
        database.run(() -> persist(entry, snapshot));
        if (backEnabled() && !blocked) {
            beginRespawnDialog(victim);
        }
    }

    public void onRespawn(Player player) {
        beginRespawnDialog(player);
    }

    public void openBack(Player player) {
        if (!player.hasPermission("anarchycombatlog.back")) {
            Texts.feedback(player, text("back.messages.no-permission", "&cVocê não tem permissão para usar /back."));
            return;
        }
        if (!backEnabled()) {
            Texts.feedback(player, text("back.messages.disabled", "&cVoltar para a morte está desativado."));
            return;
        }
        long now = System.currentTimeMillis();
        Recent entry = recent.get(player.getUniqueId());
        if (entry != null) {
            BackTarget target;
            boolean pending;
            synchronized (entry) {
                target = entry.target;
                pending = entry.pending;
            }
            if (now - target.createdAt() <= windowMillis()) {
                respondBack(player, target, pending);
                return;
            }
        }
        database.latest(player.getUniqueId(), now - windowMillis()).whenComplete((target, error) -> player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) {
                return;
            }
            if (error != null || target == null) {
                Texts.feedback(player, text("back.messages.none", "&cVocê não tem uma morte recente para voltar."));
                return;
            }
            respondBack(player, target, false);
        }, null));
    }

    public void restore(Player staff, DeathDetail detail) {
        DeathDupeState state = dropTracker != null ? dropTracker.state(detail.id()) : new DeathDupeState();
        if (!state.tryBeginRestore(staff.getName(), System.currentTimeMillis())) {
            Texts.feedback(staff, text("death-log.messages.already-restoring", "&cEsta morte já está sendo devolvida ou já foi restaurada."));
            return;
        }
        database.tryMarkRestored(detail.id(), staff.getName(), System.currentTimeMillis()).whenComplete((ok, error) -> {
            if (error != null || !Boolean.TRUE.equals(ok)) {
                state.cancelRestore();
                staff.getScheduler().run(plugin, task -> Texts.feedback(staff, text(
                        "death-log.messages.already-restored",
                        "&cOs itens desta morte já foram devolvidos anteriormente!"
                )), null);
                return;
            }
            Player target = Bukkit.getPlayer(detail.playerId());
            if (target == null) {
                state.cancelRestore();
                staff.getScheduler().run(plugin, task -> Texts.feedback(staff, Texts.fill(
                        text("death-log.messages.player-offline", "&c%player% está offline."),
                        "%player%", detail.playerName()
                )), null);
                return;
            }
            byte[] inventory = detail.inventory();
            target.getScheduler().run(plugin, task -> {
                InventoryBlob.apply(target, inventory);
                state.completeRestore(staff.getName(), System.currentTimeMillis());
                if (!staff.isOnline()) {
                    return;
                }
                staff.getScheduler().run(plugin, notify -> Texts.feedback(staff, Texts.fill(
                        text("death-log.messages.restored", "&aInventário de &f%player% &arestaurado."),
                        "%player%", detail.playerName()
                )), null);
            }, null);
        });
    }

    public void copyTo(Player staff, byte[] inventory) {
        staff.getScheduler().run(plugin, task -> {
            InventoryBlob.apply(staff, inventory);
            Texts.feedback(staff, text("death-log.messages.copied", "&aInventário da morte copiado para você."));
        }, null);
    }

    public String text(String path, String fallback) {
        return plugin.getConfig().getString(path, fallback);
    }

    public String formatTime(long epochMillis) {
        String pattern = plugin.getConfig().getString("death-log.time-format", "dd/MM HH:mm");
        if (!pattern.equals(timePattern)) {
            try {
                timeFormat = DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.systemDefault());
                timePattern = pattern;
            } catch (IllegalArgumentException ignored) {
            }
        }
        return timeFormat.format(Instant.ofEpochMilli(epochMillis));
    }

    public int pageSize() {
        return Math.min(45, Math.max(1, plugin.getConfig().getInt("death-log.page-size", 21)));
    }

    private void persist(Recent entry, NewDeath death) {
        try {
            Double safeX;
            Double safeY;
            Double safeZ;
            float safeYaw;
            synchronized (entry) {
                safeX = entry.target.safeX();
                safeY = entry.target.safeY();
                safeZ = entry.target.safeZ();
                safeYaw = entry.target.yaw();
            }
            long id = database.insertNow(death, safeX, safeY, safeZ, safeYaw);
            if (dropTracker != null && death.dropSessionToken != null) {
                dropTracker.bindDeathLogId(death.dropSessionToken, id);
            }
            boolean update = false;
            double updateX = 0;
            double updateY = 0;
            double updateZ = 0;
            float updateYaw = 0;
            synchronized (entry) {
                entry.target = entry.target.withId(id);
                if (safeX == null && entry.target.hasSafe()) {
                    update = true;
                    updateX = entry.target.safeX();
                    updateY = entry.target.safeY();
                    updateZ = entry.target.safeZ();
                    updateYaw = entry.target.yaw();
                }
            }
            if (update) {
                database.updateSafeNow(id, updateX, updateY, updateZ, updateYaw);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Falha ao gravar morte: " + e.getMessage());
        }
    }

    private void acceptSpot(Recent entry, Spot spot) {
        long id;
        synchronized (entry) {
            if (entry.target.hasSafe()) {
                return;
            }
            entry.target = entry.target.withSafe(spot.x(), spot.y(), spot.z(), spot.yaw());
            entry.pending = false;
            id = entry.target.id();
        }
        if (id <= 0L) {
            return;
        }
        database.run(() -> {
            try {
                database.updateSafeNow(id, spot.x(), spot.y(), spot.z(), spot.yaw());
            } catch (Exception e) {
                plugin.getLogger().warning("Falha ao gravar local seguro: " + e.getMessage());
            }
        });
    }

    private void finishSearch(Recent entry) {
        synchronized (entry) {
            entry.pendingTasks--;
            if (entry.pendingTasks <= 0 && !entry.target.hasSafe()) {
                entry.pending = false;
            }
        }
    }

    private void beginRespawnDialog(Player player) {
        if (!backEnabled() || !logEnabled() || !player.isOnline()) {
            return;
        }
        Recent entry = recent.get(player.getUniqueId());
        if (entry == null) {
            return;
        }
        synchronized (entry) {
            if (entry.scheduleStarted || entry.dialogShown || blocked(entry.target)) {
                return;
            }
            entry.scheduleStarted = true;
            entry.deadline = System.currentTimeMillis() + 120_000L;
        }
        pollRespawnDialog(player);
    }

    private void pollRespawnDialog(Player player) {
        Recent entry = recent.get(player.getUniqueId());
        if (entry == null || !player.isOnline()) {
            return;
        }
        synchronized (entry) {
            if (entry.dialogShown || System.currentTimeMillis() > entry.deadline) {
                return;
            }
        }
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> {
            if (!player.isOnline() || recent.get(player.getUniqueId()) == null) {
                return;
            }
            player.getScheduler().run(plugin, entityTask -> onRespawnTick(player), () -> pollRespawnDialog(player));
        }, 10L);
    }

    private void onRespawnTick(Player player) {
        Recent entry = recent.get(player.getUniqueId());
        if (entry == null || !player.isOnline()) {
            return;
        }
        if (player.isDead()) {
            pollRespawnDialog(player);
            return;
        }
        BackTarget target;
        boolean show;
        synchronized (entry) {
            if (entry.dialogShown || System.currentTimeMillis() > entry.deadline) {
                return;
            }
            target = entry.target;
            if (blocked(target)) {
                entry.dialogShown = true;
                return;
            }
            if (entry.seenAliveAt == 0L) {
                entry.seenAliveAt = System.currentTimeMillis();
            }
            long waitMillis = Math.max(10, plugin.getConfig().getInt("back.respawn-delay-ticks", 20)) * 50L;
            boolean settled = System.currentTimeMillis() - entry.seenAliveAt >= waitMillis;
            show = settled && canReturn(target);
            if (show) {
                entry.dialogShown = true;
            } else if (settled && !entry.pending && !target.hasSafe()) {
                entry.dialogShown = true;
            }
        }
        if (show) {
            openBackDialog(player, target);
            return;
        }
        synchronized (entry) {
            if (!entry.dialogShown) {
                pollRespawnDialog(player);
            }
        }
    }

    private void respondBack(Player player, BackTarget target, boolean pending) {
        if (blocked(target)) {
            Texts.feedback(player, text("back.messages.pvp", "&cVocê não pode voltar: essa morte foi para outro jogador em combate."));
            return;
        }
        if (pending && !target.hasSafe()) {
            Texts.feedback(player, text("back.messages.searching", "&7Ainda estamos marcando um local seguro. Tente de novo em instantes."));
            return;
        }
        if (!target.hasSafe()) {
            Texts.feedback(player, text("back.messages.no-safe", "&cNão havia um local seguro perto dessa morte."));
            return;
        }
        openBackDialog(player, target);
    }

    private void openBackDialog(Player player, BackTarget target) {
        MineSkyDialog.builder(fill(text("back.dialog.title", "&#7BED9FVoltar para sua morte?"), target))
                .body(fill(text("back.dialog.body", "&7Você morreu em &f%world% &7(&f%x%&7, &f%y%&7, &f%z%&7)."), target))
                .button(text("back.dialog.yes", "&#7BED9FVoltar"), p -> teleport(p, target))
                .button(text("back.dialog.no", "&cFicar aqui"), p -> {
                })
                .show(player);
    }

    private void teleport(Player player, BackTarget target) {
        if (!target.hasSafe()) {
            Texts.feedback(player, text("back.messages.no-safe", "&cNão havia um local seguro perto dessa morte."));
            return;
        }
        World world = Bukkit.getWorld(target.world());
        if (world == null) {
            Texts.feedback(player, text("back.messages.world", "&cO mundo dessa morte não está carregado."));
            return;
        }
        Location destination = new Location(world, target.safeX(), target.safeY(), target.safeZ(), target.yaw(), 0f);
        player.teleportAsync(destination).thenAccept(ok -> player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) {
                return;
            }
            if (ok) {
                sendTeleported(player, target);
            } else {
                Texts.feedback(player, text("back.messages.fail", "&cNão foi possível teleportar."));
            }
        }, null));
    }

    private void sendTeleported(Player player, BackTarget target) {
        Component message = MessageUtil.parse(fill(text(
                "back.messages.teleported",
                "&aVocê foi teleportado próximo da sua última morte. &e&nClique para ver as coordenadas exatas."
        ), target)).clickEvent(ClickEvent.callback(audience -> {
            if (audience instanceof Player clicker) {
                clicker.getScheduler().run(plugin, task -> openCoords(clicker, target), null);
            }
        }));
        player.sendMessage(message);
    }

    private void openCoords(Player player, BackTarget target) {
        MineSkyDialog.builder(fill(text("back.dialog.coords-title", "&#7BED9FCoordenadas da morte"), target))
                .body(fill(text("back.dialog.coords-body", "&7Mundo: &f%world%\n&7X: &f%x%\n&7Y: &f%y%\n&7Z: &f%z%"), target))
                .button(text("back.dialog.coords-close", "&7Fechar"), p -> {
                })
                .show(player);
    }

    private boolean canReturn(BackTarget target) {
        return target.hasSafe() && !blocked(target);
    }

    private boolean blocked(BackTarget target) {
        return denyPvp() && target.pvp();
    }

    private boolean denyPvp() {
        return plugin.getConfig().getBoolean("back.deny-on-pvp", true);
    }

    private int radius() {
        return Math.min(256, Math.max(0, plugin.getConfig().getInt("back.radius", 50)));
    }

    private int minDistance() {
        return Math.min(256, Math.max(0, plugin.getConfig().getInt("back.min-distance", 8)));
    }

    private int attempts() {
        return plugin.getConfig().getInt("back.safe-attempts", 20);
    }

    private int vertical() {
        return plugin.getConfig().getInt("back.vertical-scan", 12);
    }

    private long windowMillis() {
        return Math.max(1, plugin.getConfig().getInt("back.window-seconds", 3600)) * 1000L;
    }

    private String fill(String template, BackTarget target) {
        return Texts.fill(
                template,
                "%world%", target.world(),
                "%x%", Texts.num(target.x()),
                "%y%", Texts.num(target.y()),
                "%z%", Texts.num(target.z()),
                "%radius%", Integer.toString(radius())
        );
    }

    private void purge() {
        if (!logEnabled()) {
            return;
        }
        long days = Math.max(1, plugin.getConfig().getInt("death-log.retention-days", 3));
        database.purgeOlderThan(System.currentTimeMillis() - days * 86_400_000L);
    }

    private static String cause(PlayerDeathEvent event) {
        if (event.deathMessage() != null) {
            String plain = PlainTextComponentSerializer.plainText().serialize(event.deathMessage());
            if (!plain.isBlank()) {
                return plain.length() > 180 ? plain.substring(0, 180) : plain;
            }
        }
        if (event.getEntity().getLastDamageCause() == null) {
            return "desconhecida";
        }
        return event.getEntity().getLastDamageCause().getCause().name().toLowerCase().replace('_', ' ');
    }

    private static final class Recent {
        private BackTarget target;
        private boolean pending;
        private int pendingTasks;
        private boolean scheduleStarted;
        private boolean dialogShown;
        private long seenAliveAt;
        private long deadline;

        private Recent(BackTarget target) {
            this.target = target;
        }
    }
}
