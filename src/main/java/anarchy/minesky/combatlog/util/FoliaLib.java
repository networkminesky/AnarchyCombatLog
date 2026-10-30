package anarchy.minesky.combatlog.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class FoliaLib {

    private static final boolean IS_FOLIA;

    static {
        boolean folia = false;
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            folia = true;
        } catch (ClassNotFoundException e) {
            folia = false;
        }
        IS_FOLIA = folia;
    }

    public static boolean isFolia() {
        return IS_FOLIA;
    }

    public interface TaskCancellation {
        void cancel();
    }

    public static TaskCancellation runRepeatingAsync(Plugin plugin, Runnable runnable, long initialDelayMs, long periodMs) {
        if (IS_FOLIA) {
            try {
                Object asyncScheduler = Bukkit.class.getMethod("getAsyncScheduler").invoke(null);
                Method runAtFixedRate = asyncScheduler.getClass().getMethod(
                        "runAtFixedRate", Plugin.class, Consumer.class, long.class, long.class, TimeUnit.class
                );
                Consumer<Object> consumer = (task) -> runnable.run();
                Object scheduledTask = runAtFixedRate.invoke(asyncScheduler, new Object[]{plugin, consumer, initialDelayMs, periodMs, TimeUnit.MILLISECONDS});
                return () -> {
                    try {
                        scheduledTask.getClass().getMethod("cancel").invoke(scheduledTask);
                    } catch (Exception ignored) {}
                };
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        long delayTicks = Math.max(1, initialDelayMs / 50L);
        long periodTicks = Math.max(1, periodMs / 50L);
        org.bukkit.scheduler.BukkitTask task = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, runnable, delayTicks, periodTicks);
        return task::cancel;
    }

    public static void runOnEntity(Plugin plugin, Entity entity, Runnable runnable) {
        if (entity == null || !entity.isValid()) return;

        if (IS_FOLIA) {
            try {
                Object entityScheduler = entity.getClass().getMethod("getScheduler").invoke(entity);
                Method runMethod = entityScheduler.getClass().getMethod("run", Plugin.class, Consumer.class, Runnable.class);
                Consumer<Object> consumer = (task) -> runnable.run();
                runMethod.invoke(entityScheduler, new Object[]{plugin, consumer, null});
                return;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        if (Bukkit.isPrimaryThread()) {
            runnable.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }
}