package org.terraform.utils;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * Minimal Folia compatibility helpers. Keeps old behaviour on non-Folia servers
 * and uses region/global schedulers on Folia when available.
 */
public final class FoliaCompat {

    private static final boolean HAS_REGION_SCHEDULER;
    private static final boolean IS_FOLIA_NAME;

    static {
        boolean regionApisPresent;
        boolean foliaName;
        try {
            // Class only present in Folia/Paper threaded regions builds
            Class.forName("io.papermc.paper.threadedregions.scheduler.RegionScheduler");
            regionApisPresent = true;
            foliaName = Bukkit.getServer() != null && "Folia".equalsIgnoreCase(Bukkit.getName());
        } catch (Throwable t) {
            regionApisPresent = false;
            foliaName = false;
        }
        HAS_REGION_SCHEDULER = regionApisPresent;
        IS_FOLIA_NAME = foliaName;
    }

    private FoliaCompat() {}

    public static boolean isFolia() {
        // Historical name, but treat any server with region schedulers as "Folia-like"
        return HAS_REGION_SCHEDULER || IS_FOLIA_NAME;
    }

    public static void runGlobal(@NotNull Plugin plugin, @NotNull Runnable task) {
        if (HAS_REGION_SCHEDULER) {
            try {
                Object server = Bukkit.getServer();
                var m = server.getClass().getMethod("getGlobalRegionScheduler");
                Object scheduler = m.invoke(server);
                var exec = scheduler.getClass().getMethod("execute", Plugin.class, Runnable.class);
                exec.invoke(scheduler, plugin, task);
                return;
            } catch (Throwable ignored) {}
        }
        Bukkit.getScheduler().runTask(plugin, task);
    }

    public static void runGlobalLater(@NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
        if (HAS_REGION_SCHEDULER) {
            try {
                Object server = Bukkit.getServer();
                var m = server.getClass().getMethod("getGlobalRegionScheduler");
                Object scheduler = m.invoke(server);
                // Signature: runDelayed(Plugin, Consumer<ScheduledTask>, long)
                var scheduledTaskClass = Class.forName("io.papermc.paper.threadedregions.scheduler.ScheduledTask");
                var consumerClass = Class.forName("java.util.function.Consumer");
                var runDelayed = scheduler.getClass().getMethod("runDelayed", Plugin.class, consumerClass, long.class);
                Object consumer = java.lang.reflect.Proxy.newProxyInstance(
                        FoliaCompat.class.getClassLoader(),
                        new Class[] { consumerClass },
                        (proxy, method, args) -> {
                            if ("accept".equals(method.getName())) {
                                task.run();
                                return null;
                            }
                            throw new UnsupportedOperationException();
                        }
                );
                runDelayed.invoke(scheduler, plugin, consumer, delayTicks);
                return;
            } catch (Throwable ignored) {}
        }
        Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
    }

    public static void runRegion(@NotNull Plugin plugin, @NotNull World world, int chunkX, int chunkZ, @NotNull Runnable task) {
        if (HAS_REGION_SCHEDULER) {
            try {
                Object server = Bukkit.getServer();
                var m = server.getClass().getMethod("getRegionScheduler");
                Object scheduler = m.invoke(server);
                var exec = scheduler.getClass().getMethod("execute", Plugin.class, World.class, int.class, int.class, Runnable.class);
                exec.invoke(scheduler, plugin, world, chunkX, chunkZ, task);
                return;
            } catch (Throwable ignored) {}
        }
        Bukkit.getScheduler().runTask(plugin, task);
    }

    public static void runAsync(@NotNull Plugin plugin, @NotNull Runnable task) {
        // Async is supported everywhere, keep legacy scheduler for compatibility.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
    }

    public static void runAtPlayer(@NotNull Plugin plugin, @NotNull Player player, @NotNull Runnable task) {
        World world = player.getWorld();
        int cx = player.getLocation().getBlockX() >> 4;
        int cz = player.getLocation().getBlockZ() >> 4;
        runRegion(plugin, world, cx, cz, task);
    }
}
