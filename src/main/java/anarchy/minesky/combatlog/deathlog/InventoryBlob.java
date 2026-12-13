package anarchy.minesky.combatlog.deathlog;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.nio.ByteBuffer;

public final class InventoryBlob {

    private InventoryBlob() {
    }

    public static final class Decoded {
        public final ItemStack[] storage = new ItemStack[36];
        public final ItemStack[] armor = new ItemStack[4];
        public ItemStack offhand;
        public int held;
    }

    public static byte[] encode(PlayerInventory inventory) {
        ItemStack[] slots = new ItemStack[41];
        ItemStack[] storage = inventory.getStorageContents();
        System.arraycopy(storage, 0, slots, 0, Math.min(36, storage.length));
        ItemStack[] armor = inventory.getArmorContents();
        System.arraycopy(armor, 0, slots, 36, Math.min(4, armor.length));
        slots[40] = inventory.getItemInOffHand();

        byte[][] raw = new byte[41][];
        int count = 0;
        int size = 3;
        for (int i = 0; i < slots.length; i++) {
            ItemStack stack = slots[i];
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
                continue;
            }
            byte[] data = stack.serializeAsBytes();
            raw[i] = data;
            count++;
            size += 1 + 4 + data.length;
        }

        ByteBuffer buffer = ByteBuffer.allocate(size);
        buffer.put((byte) 1);
        buffer.put((byte) inventory.getHeldItemSlot());
        buffer.put((byte) count);
        for (int i = 0; i < raw.length; i++) {
            if (raw[i] == null) {
                continue;
            }
            buffer.put((byte) i);
            buffer.putInt(raw[i].length);
            buffer.put(raw[i]);
        }
        return buffer.array();
    }

    public static Decoded decode(byte[] data) {
        if (data == null || data.length < 3) {
            return null;
        }
        try {
            ByteBuffer buffer = ByteBuffer.wrap(data);
            int version = buffer.get();
            if (version != 1) {
                return null;
            }
            Decoded decoded = new Decoded();
            decoded.held = buffer.get();
            int count = buffer.get() & 0xFF;
            for (int i = 0; i < count; i++) {
                if (buffer.remaining() < 5) {
                    return null;
                }
                int slot = buffer.get() & 0xFF;
                int length = buffer.getInt();
                if (length < 0 || buffer.remaining() < length || slot > 40) {
                    return null;
                }
                byte[] raw = new byte[length];
                buffer.get(raw);
                ItemStack stack = ItemStack.deserializeBytes(raw);
                if (slot < 36) {
                    decoded.storage[slot] = stack;
                } else if (slot < 40) {
                    decoded.armor[slot - 36] = stack;
                } else {
                    decoded.offhand = stack;
                }
            }
            return decoded;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void apply(Player player, byte[] data) {
        Decoded decoded = decode(data);
        if (decoded == null) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        inventory.setStorageContents(decoded.storage);
        inventory.setArmorContents(decoded.armor);
        inventory.setItemInOffHand(decoded.offhand == null ? ItemStack.empty() : decoded.offhand);
        if (decoded.held >= 0 && decoded.held <= 8) {
            inventory.setHeldItemSlot(decoded.held);
        }
    }
}
