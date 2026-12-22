package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.AnarchyCombatLog;
import anarchy.minesky.combatlog.deathlog.DeathModels.DeathDetail;
import anarchy.minesky.combatlog.deathlog.DeathModels.DeathRow;
import anarchy.minesky.combatlog.deathlog.DeathModels.PickedItemEntry;
import anarchy.minesky.combatlog.deathlog.InventoryBlob.Decoded;
import anarchy.minesky.combatlog.util.MessageUtil;
import anarchy.minesky.core.api.dialogapi.DialogResponse;
import anarchy.minesky.core.api.dialogapi.MineSkyDialog;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public final class DeathMenus implements Listener {

    private static final int PICKED_ITEMS_PAGE_SIZE = 45;

    private final AnarchyCombatLog plugin;
    private final DeathLogService service;
    private final NamespacedKey actionKey;
    private final NamespacedKey idKey;

    public DeathMenus(AnarchyCombatLog plugin, DeathLogService service) {
        this.plugin = plugin;
        this.service = service;
        this.actionKey = new NamespacedKey(plugin, "death_action");
        this.idKey = new NamespacedKey(plugin, "death_id");
    }

    public void openList(Player player, String filter, int page) {
        if (!player.hasPermission("anarchycombatlog.deathlog")) {
            Texts.feedback(player, service.text("death-log.messages.no-permission", "&cVocê não tem permissão para ver logs de morte."));
            return;
        }
        if (!service.logEnabled()) {
            Texts.feedback(player, service.text("death-log.messages.disabled", "&cO log de mortes está desativado."));
            return;
        }
        int safePage = Math.max(0, page);
        int pageSize = service.pageSize();
        String name = filter == null || filter.isBlank() ? null : filter.trim();
        service.database().list(name, pageSize, safePage * pageSize).whenComplete((rows, error) -> player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) {
                return;
            }
            if (error != null || rows == null) {
                Texts.feedback(player, service.text("death-log.messages.failed", "&cNão foi possível ler essa morte."));
                return;
            }
            renderList(player, name, safePage, pageSize, rows);
        }, null));
    }

    public void openDetail(Player player, long id, String filter, int page) {
        service.database().detail(id).thenCompose(detail -> {
            if (detail == null) {
                return java.util.concurrent.CompletableFuture.completedFuture(null);
            }
            return service.database().pickedItemPreviews(id, 5).thenApply(previews -> new DetailBundle(detail, previews));
        }).whenComplete((bundle, error) -> player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) {
                return;
            }
            if (error != null || bundle == null) {
                Texts.feedback(player, service.text("death-log.messages.not-found", "&cEssa morte não existe mais."));
                openList(player, filter, page);
                return;
            }
            DeathDropTracker tracker = plugin.getDeathDropTracker();
            if (tracker != null) {
                tracker.hydrate(
                        bundle.detail().id(),
                        bundle.detail().pickedUpCount(),
                        bundle.detail().destroyedCount(),
                        bundle.detail().pickedUpSummary(),
                        bundle.detail().restoredBy(),
                        bundle.detail().restoredAt() > 0L ? bundle.detail().restoredAt() : null
                );
                tracker.hydratePreviews(bundle.detail().id(), bundle.previews());
            }
            renderDetail(player, bundle.detail(), bundle.previews(), filter, page);
        }, null));
    }

    public void openPickedItems(Player player, DeathDetail detail, String filter, int detailPage, int pickedPage) {
        int safePickedPage = Math.max(0, pickedPage);
        service.database().listPickedItems(detail.id(), PICKED_ITEMS_PAGE_SIZE, safePickedPage * PICKED_ITEMS_PAGE_SIZE)
                .whenComplete((entries, error) -> player.getScheduler().run(plugin, task -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (error != null || entries == null) {
                        Texts.feedback(player, service.text("death-log.messages.failed", "&cNão foi possível ler essa morte."));
                        return;
                    }
                    boolean hasNext = entries.size() == PICKED_ITEMS_PAGE_SIZE;
                    renderPickedItems(player, detail, filter, detailPage, safePickedPage, hasNext, entries);
                }, null));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof DeathHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType().isAir() || item.getItemMeta() == null) {
            return;
        }
        String action = item.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if (action == null) {
            return;
        }
        if (!player.hasPermission("anarchycombatlog.deathlog")) {
            player.closeInventory();
            return;
        }
        switch (action) {
            case "open" -> {
                Long id = item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.LONG);
                if (holder instanceof ListHolder list && id != null) {
                    openDetail(player, id, list.filter, list.page);
                }
            }
            case "prev" -> {
                if (holder instanceof ListHolder list && list.page > 0) {
                    openList(player, list.filter, list.page - 1);
                }
            }
            case "next" -> {
                if (holder instanceof ListHolder list && list.hasNext) {
                    openList(player, list.filter, list.page + 1);
                }
            }
            case "filter" -> {
                if (holder instanceof ListHolder list) {
                    player.closeInventory();
                    player.getScheduler().run(plugin, task -> showFilter(player, list.filter), null);
                }
            }
            case "back" -> {
                if (holder instanceof DetailHolder detail) {
                    openList(player, detail.filter, detail.page);
                }
            }
            case "restore" -> {
                if (holder instanceof DetailHolder detail) {
                    confirmRestore(player, detail);
                }
            }
            case "copy" -> {
                if (holder instanceof DetailHolder detail) {
                    confirm(player, detail, "death-log.gui.confirm-copy-title", "&bCopiar inventário",
                            "death-log.gui.confirm-copy-body", "&7Seu inventário será substituído pelo desta morte.",
                            (staff, data) -> service.copyTo(staff, data.inventory()));
                }
            }
            case "picked_open" -> {
                if (holder instanceof DetailHolder detail) {
                    if (detail.detail.pickedUpCount() <= 0) {
                        Texts.feedback(player, service.text(
                                "death-log.gui.picked-none",
                                "&7Nenhum item desta morte foi pego do chão."
                        ));
                        return;
                    }
                    openPickedItems(player, detail.detail, detail.filter, detail.page, 0);
                }
            }
            case "picked_back" -> {
                if (holder instanceof PickedItemsHolder picked) {
                    openDetail(player, picked.detail.id(), picked.filter, picked.detailPage);
                }
            }
            case "picked_prev" -> {
                if (holder instanceof PickedItemsHolder picked && picked.pickedPage > 0) {
                    openPickedItems(player, picked.detail, picked.filter, picked.detailPage, picked.pickedPage - 1);
                }
            }
            case "picked_next" -> {
                if (holder instanceof PickedItemsHolder picked && picked.hasNext) {
                    openPickedItems(player, picked.detail, picked.filter, picked.detailPage, picked.pickedPage + 1);
                }
            }
            case "delete" -> {
                if (holder instanceof DetailHolder detail) {
                    confirm(player, detail, "death-log.gui.confirm-delete-title", "&cApagar morte",
                            "death-log.gui.confirm-delete-body", "&7Apagar o log de &f%player%&7?",
                            (staff, data) -> service.database().delete(data.id()).whenComplete((ok, error) -> staff.getScheduler().run(plugin, task -> {
                                if (!staff.isOnline()) {
                                    return;
                                }
                                Texts.feedback(staff, service.text("death-log.messages.deleted", "&eLog de morte apagado."));
                                openList(staff, detail.filter, detail.page);
                            }, null)));
                }
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof DeathHolder) {
            event.setCancelled(true);
        }
    }

    private void renderList(Player player, String filter, int page, int pageSize, List<DeathRow> rows) {
        ListHolder holder = new ListHolder(filter, page, rows.size() == pageSize);
        String title = filter == null
                ? service.text("death-log.gui.list-title", "&8Mortes recentes")
                : Texts.fill(service.text("death-log.gui.list-title-player", "&8Mortes de &f%player%"), "%player%", filter);
        Inventory inventory = Bukkit.createInventory(holder, 54, MessageUtil.parse(title));
        holder.inventory = inventory;
        for (int i = 0; i < rows.size() && i < pageSize && i < 45; i++) {
            inventory.setItem(i, head(rows.get(i)));
        }
        if (rows.isEmpty()) {
            inventory.setItem(22, button(Material.BARRIER, "none", 0L,
                    service.text("death-log.gui.empty-name", "&7Nenhuma morte"),
                    plugin.getConfig().getStringList("death-log.gui.empty-lore")));
        }
        if (page > 0) {
            inventory.setItem(45, button(Material.ARROW, "prev", 0L, service.text("death-log.gui.previous", "&ePágina anterior"), List.of()));
        }
        inventory.setItem(49, button(Material.HOPPER, "filter", 0L, service.text("death-log.gui.filter", "&bFiltrar jogador"), List.of()));
        if (holder.hasNext) {
            inventory.setItem(53, button(Material.ARROW, "next", 0L, service.text("death-log.gui.next", "&ePróxima página"), List.of()));
        }
        player.openInventory(inventory);
    }

    private void renderDetail(Player player, DeathDetail detail, List<String> pickedPreviews, String filter, int page) {
        DetailHolder holder = new DetailHolder(detail, filter, page);
        String title = Texts.fill(service.text("death-log.gui.detail-title", "&8Morte de &f%player%"), "%player%", detail.playerName());
        Inventory inventory = Bukkit.createInventory(holder, 54, MessageUtil.parse(title));
        holder.inventory = inventory;
        Decoded decoded = InventoryBlob.decode(detail.inventory());
        if (decoded != null) {
            inventory.setItem(1, decoded.armor[3]);
            inventory.setItem(2, decoded.armor[2]);
            inventory.setItem(3, decoded.armor[1]);
            inventory.setItem(4, decoded.armor[0]);
            inventory.setItem(5, decoded.offhand);
            for (int slot = 9; slot < 36; slot++) {
                inventory.setItem(slot, decoded.storage[slot]);
            }
            for (int slot = 0; slot < 9; slot++) {
                inventory.setItem(36 + slot, decoded.storage[slot]);
            }
        }
        inventory.setItem(0, skullInfo(detail));
        inventory.setItem(6, button(Material.BOOK, "info", detail.id(),
                service.text("death-log.gui.info-name", "&fInformações"),
                filledLore("death-log.gui.info-lore", detail)));
        inventory.setItem(45, button(Material.ARROW, "back", detail.id(), service.text("death-log.gui.back", "&7Voltar"), List.of()));
        inventory.setItem(48, button(
                Material.HOPPER,
                "picked_open",
                detail.id(),
                service.text("death-log.gui.picked-items", "&eItens Pegos do Chão"),
                pickedButtonLore(detail, pickedPreviews)
        ));
        inventory.setItem(47, button(Material.LIME_DYE, "restore", detail.id(), service.text("death-log.gui.restore", "&aRestaurar para o jogador"), List.of()));
        inventory.setItem(49, button(Material.CHEST, "copy", detail.id(), service.text("death-log.gui.copy", "&bCopiar para o meu inventário"), List.of()));
        inventory.setItem(51, button(Material.BARRIER, "delete", detail.id(), service.text("death-log.gui.delete", "&cApagar morte"), List.of()));
        player.openInventory(inventory);
    }

    private void renderPickedItems(
            Player player,
            DeathDetail detail,
            String filter,
            int detailPage,
            int pickedPage,
            boolean hasNext,
            List<PickedItemEntry> entries
    ) {
        PickedItemsHolder holder = new PickedItemsHolder(detail, filter, detailPage, pickedPage, hasNext);
        String title = Texts.fill(
                service.text("death-log.gui.picked-title", "&8Itens pegos — &f%player%"),
                "%player%", detail.playerName()
        );
        Inventory inventory = Bukkit.createInventory(holder, 54, MessageUtil.parse(title));
        holder.inventory = inventory;
        for (int i = 0; i < entries.size() && i < PICKED_ITEMS_PAGE_SIZE; i++) {
            PickedItemEntry entry = entries.get(i);
            String time = service.formatTime(entry.pickedAt());
            inventory.setItem(i, PickedItemDisplay.displayStack(entry, time));
        }
        inventory.setItem(45, button(Material.ARROW, "picked_back", detail.id(),
                service.text("death-log.gui.picked-back", "&7Voltar à morte"), List.of()));
        if (pickedPage > 0) {
            inventory.setItem(46, button(Material.ARROW, "picked_prev", detail.id(),
                    service.text("death-log.gui.previous", "&ePágina anterior"), List.of()));
        }
        if (hasNext) {
            inventory.setItem(53, button(Material.ARROW, "picked_next", detail.id(),
                    service.text("death-log.gui.next", "&ePróxima página"), List.of()));
        }
        player.openInventory(inventory);
    }

    private List<String> pickedButtonLore(DeathDetail detail, List<String> previews) {
        List<String> lore = new ArrayList<>();
        if (detail.pickedUpCount() <= 0) {
            lore.add(service.text("death-log.gui.picked-none", "&7Nenhum item desta morte foi pego do chão."));
            return lore;
        }
        lore.add(Texts.fill(
                service.text("death-log.gui.picked-total", "&7Total (unidades): &f%count%"),
                "%count%", Integer.toString(detail.pickedUpCount())
        ));
        if (previews == null || previews.isEmpty()) {
            DeathDupeState state = plugin.getDeathDropTracker() != null
                    ? plugin.getDeathDropTracker().state(detail.id())
                    : null;
            if (state != null && !state.pickedItemPreviewLines().isEmpty()) {
                lore.addAll(state.pickedItemPreviewLines());
            }
        } else {
            lore.addAll(previews);
        }
        lore.add("");
        lore.add(service.text("death-log.gui.picked-open-hint", "&eClique para abrir a lista completa"));
        return lore;
    }

    private ItemStack head(DeathRow row) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof SkullMeta skull) {
            skull.setOwningPlayer(Bukkit.getOfflinePlayer(row.playerId()));
        }
        meta.displayName(MessageUtil.parse(Texts.fill(service.text("death-log.gui.head-name", "&f%player%"), "%player%", row.playerName())));
        meta.lore(components(filledLore("death-log.gui.head-lore", row)));
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "open");
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.LONG, row.id());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack button(Material material, String action, long id, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtil.parse(name));
        if (lore != null && !lore.isEmpty()) {
            meta.lore(components(lore));
        }
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        if (id > 0L) {
            meta.getPersistentDataContainer().set(idKey, PersistentDataType.LONG, id);
        }
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack skullInfo(DeathDetail detail) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof SkullMeta skull) {
            skull.setOwningPlayer(Bukkit.getOfflinePlayer(detail.playerId()));
        }
        meta.displayName(MessageUtil.parse(Texts.fill(service.text("death-log.gui.head-name", "&f%player%"), "%player%", detail.playerName())));
        meta.lore(components(filledLore("death-log.gui.head-lore", detail)));
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "info");
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.LONG, detail.id());
        item.setItemMeta(meta);
        return item;
    }

    private List<String> filledLore(String path, DeathRow row) {
        return fillCommon(path, row.playerName(), row.killerName(), row.cause(), row.world(), row.x(), row.y(), row.z(), row.createdAt(),
                row.inCombat(), row.combatLogQuit(), row.combatOpponentName(), row.pickedUpCount(), row.pickedUpSummary(), row.restored(), row.restoredBy(), 0);
    }

    private List<String> filledLore(String path, DeathDetail detail) {
        return fillCommon(path, detail.playerName(), detail.killerName(), detail.cause(), detail.world(), detail.x(), detail.y(), detail.z(), detail.createdAt(),
                detail.inCombat(), detail.combatLogQuit(), detail.combatOpponentName(), detail.pickedUpCount(), detail.pickedUpSummary(), detail.restored(), detail.restoredBy(), detail.destroyedCount());
    }

    private List<String> fillCommon(
            String path,
            String playerName,
            String killerName,
            String causeText,
            String world,
            double x,
            double y,
            double z,
            long createdAt,
            boolean inCombat,
            boolean combatLogQuit,
            String combatOpponent,
            int pickedUpCount,
            String pickedSummary,
            boolean restored,
            String restoredBy,
            int destroyedCount
    ) {
        List<String> lines = plugin.getConfig().getStringList(path);
        if (lines.isEmpty()) {
            lines = List.of("&7Quando: &f%time%", "&7Causa: &f%cause%");
        }
        String killer = killerName == null || killerName.isBlank() ? "nenhum" : killerName;
        String cause = causeText == null || causeText.isBlank() ? "desconhecida" : causeText;
        String combatStatus = combatStatusLine(inCombat, combatLogQuit, combatOpponent);
        String pickupLine = pickedUpCount > 0
                ? "&eItens pegos do chão: &f" + pickedUpCount + " &7(" + formatSummary(pickedSummary) + ")"
                : "&aItens pegos do chão: &f0";
        String restoredLine = restored
                ? "&cJá devolvido por: &f" + (restoredBy != null ? restoredBy : "?")
                : "&aItens devolvidos: &fNão";
        if (destroyedCount > 0) {
            pickupLine = pickupLine + " &8| &7destruídos: &f" + destroyedCount;
        }
        List<String> filled = new ArrayList<>(lines.size());
        for (String line : lines) {
            filled.add(Texts.fill(line,
                    "%player%", playerName,
                    "%time%", service.formatTime(createdAt),
                    "%cause%", cause,
                    "%killer%", killer,
                    "%world%", world,
                    "%x%", Texts.num(x),
                    "%y%", Texts.num(y),
                    "%z%", Texts.num(z),
                    "%combat_status%", combatStatus,
                    "%picked_up%", String.valueOf(pickedUpCount),
                    "%picked_up_by%", formatSummary(pickedSummary),
                    "%restored%", restored ? "Sim" : "Não",
                    "%restored_by%", restoredBy != null ? restoredBy : "-"
            ));
        }
        filled.add("");
        filled.add("&7Em combate: &f" + combatStatus);
        filled.add(pickupLine);
        filled.add(restoredLine);
        return filled;
    }

    private static String combatStatusLine(boolean inCombat, boolean combatLogQuit, String opponent) {
        if (!inCombat) {
            return "Não";
        }
        String vs = opponent == null || opponent.isBlank() ? "?" : opponent;
        if (combatLogQuit) {
            return "Sim (Deslogou em combate vs " + vs + ")";
        }
        return "Sim (vs " + vs + ")";
    }

    private static String formatSummary(String summary) {
        if (summary == null || summary.isBlank()) {
            return "-";
        }
        return summary.replace(';', ',').replace('=', ':');
    }

    private List<Component> components(List<String> lines) {
        List<Component> components = new ArrayList<>(lines.size());
        for (String line : lines) {
            components.add(MessageUtil.parse(line));
        }
        return components;
    }

    private void showFilter(Player player, String current) {
        MineSkyDialog.builder(service.text("death-log.gui.filter-title", "&#7BED9FFiltrar mortes"))
                .body(service.text("death-log.gui.filter-body", "&7Digite o nick. Vazio mostra o servidor inteiro."))
                .textInput("player", service.text("death-log.gui.filter-input", "&fJogador"), "Nick", current == null ? "" : current)
                .button(service.text("death-log.gui.filter-search", "&#7BED9FBuscar"), (BiConsumer<Player, DialogResponse>) (staff, response) -> {
                    String name = response.getText("player", "").trim();
                    openList(staff, name.isEmpty() ? null : name, 0);
                })
                .button(service.text("death-log.gui.filter-clear", "&7Servidor todo"), staff -> openList(staff, null, 0))
                .show(player);
    }

    private void confirmRestore(Player player, DetailHolder holder) {
        DeathDetail detail = holder.detail;
        DeathDupeState state = plugin.getDeathDropTracker() != null
                ? plugin.getDeathDropTracker().state(detail.id())
                : new DeathDupeState();
        player.closeInventory();
        service.database().pickedItemPreviews(detail.id(), 5).whenComplete((previews, error) -> player.getScheduler().run(plugin, task -> {
            if (!player.isOnline()) {
                return;
            }
            StringBuilder body = new StringBuilder();
            body.append(Texts.fill(
                    service.text("death-log.gui.confirm-restore-body", "&7Substituir o inventário de &f%player%&7 por esta morte?"),
                    "%player%", detail.playerName()
            ));
            if (detail.pickedUpCount() > 0 || state.pickedUpCount() > 0) {
                int count = Math.max(detail.pickedUpCount(), state.pickedUpCount());
                String who = state.summaryCollectors(5);
                if (who.isBlank()) {
                    who = formatSummary(detail.pickedUpSummary());
                }
                body.append("\n\n&e&lALERTA ANTI-DUPE: &c").append(count)
                        .append(" unidades desta morte já foram pegas do chão por: &f").append(who)
                        .append("\n&cDevolver pode duplicar itens!");
                if (previews != null && !previews.isEmpty()) {
                    body.append("\n&7Exemplos:");
                    for (String line : previews) {
                        body.append("\n&8").append(line);
                    }
                }
            }
            if (detail.restored() || state.alreadyRestored()) {
                String staff = detail.restoredBy() != null ? detail.restoredBy() : state.restoredBy();
                body.append("\n\n&c&lALERTA: &7Os itens desta morte já foram devolvidos anteriormente por &f")
                        .append(staff != null ? staff : "?").append("&7!");
            }
            String finalBody = body.toString();
            MineSkyDialog.builder(service.text("death-log.gui.confirm-restore-title", "&aRestaurar inventário"))
                    .body(finalBody)
                    .button(service.text("death-log.gui.confirm-yes", "&aConfirmar"), staff -> service.restore(staff, detail))
                    .button(service.text("death-log.gui.confirm-no", "&cCancelar"), staff ->
                            openDetail(staff, detail.id(), holder.filter, holder.page))
                    .show(player);
        }, null));
    }

    private void confirm(Player player, DetailHolder holder, String titlePath, String titleFallback, String bodyPath, String bodyFallback, BiConsumer<Player, DeathDetail> action) {
        player.closeInventory();
        String body = Texts.fill(service.text(bodyPath, bodyFallback), "%player%", holder.detail.playerName());
        player.getScheduler().run(plugin, task -> MineSkyDialog.builder(service.text(titlePath, titleFallback))
                .body(body)
                .button(service.text("death-log.gui.confirm-yes", "&aConfirmar"), staff -> action.accept(staff, holder.detail))
                .button(service.text("death-log.gui.confirm-no", "&cCancelar"), staff -> openDetail(staff, holder.detail.id(), holder.filter, holder.page))
                .show(player), null);
    }

    private record DetailBundle(DeathDetail detail, List<String> previews) {
    }

    private interface DeathHolder extends InventoryHolder {
    }

    private static final class ListHolder implements DeathHolder {
        private final String filter;
        private final int page;
        private final boolean hasNext;
        private Inventory inventory;

        private ListHolder(String filter, int page, boolean hasNext) {
            this.filter = filter;
            this.page = page;
            this.hasNext = hasNext;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class DetailHolder implements DeathHolder {
        private final DeathDetail detail;
        private final String filter;
        private final int page;
        private Inventory inventory;

        private DetailHolder(DeathDetail detail, String filter, int page) {
            this.detail = detail;
            this.filter = filter;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class PickedItemsHolder implements DeathHolder {
        private final DeathDetail detail;
        private final String filter;
        private final int detailPage;
        private final int pickedPage;
        private final boolean hasNext;
        private Inventory inventory;

        private PickedItemsHolder(DeathDetail detail, String filter, int detailPage, int pickedPage, boolean hasNext) {
            this.detail = detail;
            this.filter = filter;
            this.detailPage = detailPage;
            this.pickedPage = pickedPage;
            this.hasNext = hasNext;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
