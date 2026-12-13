package anarchy.minesky.combatlog.deathlog;

import anarchy.minesky.combatlog.util.MessageUtil;
import anarchy.minesky.core.api.feedback.FeedbackAPI;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.Locale;

public final class Texts {

    private Texts() {
    }

    public static String fill(String template, String... pairs) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String out = template;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String value = pairs[i + 1] == null ? "" : pairs[i + 1];
            out = out.replace(pairs[i], value);
        }
        return out;
    }

    public static String num(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    public static void feedback(Player player, String message) {
        if (player == null || message == null || message.isEmpty()) {
            return;
        }
        Component component = MessageUtil.parse(message);
        FeedbackAPI.display(player, component);
    }
}
