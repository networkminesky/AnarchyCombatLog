package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.deathlog.DeathModels.PickedItemEntry;
import anarchy.minesky.combatlog.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class PickedItemDisplay {

    private PickedItemDisplay() {
    }

    public static ItemStack displayStack(PickedItemEntry entry, String timeFormatted) {
        ItemStack stack = ItemStack.deserializeBytes(entry.itemBytes());
        stack.setAmount(Math.max(1, Math.min(stack.getMaxStackSize(), entry.amount())));
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        List<Component> lore = meta.lore();
        if (lore == null) {
            lore = new ArrayList<>();
        } else {
            lore = new ArrayList<>(lore);
        }
        lore.add(Component.empty());
        lore.add(MessageUtil.parse("&7Pego por: &f" + entry.pickerName()));
        lore.add(MessageUtil.parse("&7Quantidade pega: &f" + entry.amount()));
        lore.add(MessageUtil.parse("&7Horário: &f" + timeFormatted));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }
}