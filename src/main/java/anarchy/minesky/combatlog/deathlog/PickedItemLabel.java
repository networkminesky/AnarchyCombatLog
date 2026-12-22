package anarchy.minesky.combatlog.deathlog;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Rótulo legível para resumos de itens pegos.
 */
public final class PickedItemLabel {

    private PickedItemLabel() {
    }

    public static String describe(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return "Vazio";
        }
        return describe(stack.getAmount(), stack.getType(), displayName(stack));
    }

    public static String describe(int amount, Material material, String customName) {
        int qty = Math.max(1, amount);
        String name = customName;
        if (name == null || name.isBlank()) {
            name = formatMaterial(material);
        }
        return qty + "x " + name;
    }

    public static String previewLine(String label, String pickerName) {
        String who = pickerName == null || pickerName.isBlank() ? "?" : pickerName;
        return "- " + label + " (por " + who + ")";
    }

    private static String displayName(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return null;
        }
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(meta.displayName());
    }

    private static String formatMaterial(Material material) {
        if (material == null) {
            return "Item";
        }
        String raw = material.name().toLowerCase().replace('_', ' ');
        if (raw.isEmpty()) {
            return "Item";
        }
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }
}