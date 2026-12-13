package anarchy.minesky.combatlog.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MessageUtil {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([a-fA-F0-9]{6})");
    private static final Pattern CUSTOM_HEAD_PATTERN = Pattern.compile("\\{head:([a-zA-Z0-9_]+)\\}", Pattern.CASE_INSENSITIVE);

    public static Component parse(String text) {
        return parse(text, "", "", "", "");
    }

    public static Component parse(String text, Player player, Player opponent) {
        String playerName = player != null ? player.getName() : "Desconhecido";
        String playerUuid = player != null ? player.getUniqueId().toString() : "";
        String opponentName = opponent != null ? opponent.getName() : "Desconhecido";
        String opponentUuid = opponent != null ? opponent.getUniqueId().toString() : "";

        return parse(text, playerName, playerUuid, opponentName, opponentUuid);
    }

    public static Component parse(String text, String playerName, String playerUuid, String opponentName, String opponentUuid) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }

        String processed = text
                .replace("%player%", playerName != null ? playerName : "")
                .replace("%opponent%", opponentName != null ? opponentName : "");

        String playerHead = (playerUuid != null && !playerUuid.isEmpty()) ? playerUuid : playerName;
        String opponentHead = (opponentUuid != null && !opponentUuid.isEmpty()) ? opponentUuid : opponentName;

        processed = processed
                .replace("{head:player}", (playerHead != null && !playerHead.isEmpty()) ? "<head:" + playerHead + ">" : "")
                .replace("{head:opponent}", (opponentHead != null && !opponentHead.isEmpty()) ? "<head:" + opponentHead + ">" : "");

        Matcher headMatcher = CUSTOM_HEAD_PATTERN.matcher(processed);
        StringBuffer headSb = new StringBuffer();
        while (headMatcher.find()) {
            String customName = headMatcher.group(1);
            headMatcher.appendReplacement(headSb, "<head:" + customName + ">");
        }
        headMatcher.appendTail(headSb);
        processed = headSb.toString();

        Matcher hexMatcher = HEX_PATTERN.matcher(processed);
        StringBuffer hexSb = new StringBuffer();
        while (hexMatcher.find()) {
            hexMatcher.appendReplacement(hexSb, "<#" + hexMatcher.group(1) + ">");
        }
        hexMatcher.appendTail(hexSb);
        processed = hexSb.toString();

        processed = convertLegacyToMiniMessage(processed);

        return MINI_MESSAGE.deserialize(processed);
    }

    private static String convertLegacyToMiniMessage(String text) {
        return text
                .replace("&0", "<black>")
                .replace("&1", "<dark_blue>")
                .replace("&2", "<dark_green>")
                .replace("&3", "<dark_aqua>")
                .replace("&4", "<dark_red>")
                .replace("&5", "<dark_purple>")
                .replace("&6", "<gold>")
                .replace("&7", "<gray>")
                .replace("&8", "<dark_gray>")
                .replace("&9", "<blue>")
                .replace("&a", "<green>")
                .replace("&b", "<aqua>")
                .replace("&c", "<red>")
                .replace("&d", "<light_purple>")
                .replace("&e", "<yellow>")
                .replace("&f", "<white>")
                .replace("&l", "<bold>")
                .replace("&m", "<strikethrough>")
                .replace("&n", "<underlined>")
                .replace("&o", "<italic>")
                .replace("&k", "<obfuscated>")
                .replace("&r", "<reset>");
    }
}