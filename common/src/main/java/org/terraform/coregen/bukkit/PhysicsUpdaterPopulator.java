package org.terraform.coregen.bukkit;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import org.terraform.data.SimpleChunkLocation;
import org.terraform.data.SimpleLocation;
import org.terraform.main.TerraformGeneratorPlugin;
import org.terraform.main.config.TConfig;
import org.terraform.utils.FoliaCompat;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PhysicsUpdaterPopulator extends BlockPopulator implements Listener {

    // SimpleChunkLocation to a collection of simplelocations
    public static final @NotNull Map<SimpleChunkLocation, Collection<SimpleLocation>> cache = new ConcurrentHashMap<>();
    private static boolean flushIsQueued = false;
    // private final TerraformWorld tw;

    public PhysicsUpdaterPopulator() {
        // this.tw = tw;
        Bukkit.getPluginManager().registerEvents(this, TerraformGeneratorPlugin.get());
    }

    public static void pushChange(String world, @NotNull SimpleLocation loc) {

        if (!flushIsQueued && cache.size() > TConfig.c.DEVSTUFF_FLUSH_PATCHER_CACHE_FREQUENCY) {
            flushIsQueued = true;
            FoliaCompat.runGlobal(TerraformGeneratorPlugin.get(), () -> {
                flushChanges();
                flushIsQueued = false;
            });
        }

        SimpleChunkLocation scl = new SimpleChunkLocation(world, loc.getX(), loc.getY(), loc.getZ());
        if (!cache.containsKey(scl)) {
            cache.put(scl, new ArrayList<>());
        }

        cache.get(scl).add(loc);
    }

    public static void flushChanges() {
        if (cache.isEmpty()) {
            return;
        }
        TerraformGeneratorPlugin.logger.info("[PhysicsUpdaterPopulator] Flushing repairs ("
                                             + cache.size()
                                             + " chunks)");
        ArrayList<SimpleChunkLocation> locs = new ArrayList<>(cache.keySet());
        for (SimpleChunkLocation scl : locs) {
            World w = Bukkit.getWorld(scl.getWorld());
            if (w == null) continue;

            Runnable apply = () -> {
                Collection<SimpleLocation> changes = cache.remove(scl);
                if (changes == null) return;
                for (SimpleLocation entry : changes) {
                    Block target = w.getBlockAt(entry.getX(), entry.getY(), entry.getZ());
                    BlockData old = target.getBlockData();
                    target.setType(Material.AIR);
                    target.setBlockData(old, true);
                }
            };

            if (FoliaCompat.isFolia()) {
                FoliaCompat.runRegion(TerraformGeneratorPlugin.get(), w, scl.getX(), scl.getZ(), apply);
            } else {
                if (w.isChunkLoaded(scl.getX(), scl.getZ())) {
                    apply.run();
                } else {
                    // Let the event handler do it
                    w.loadChunk(scl.getX(), scl.getZ());
                }
            }
        }
    }

    @Override
    public void populate(@NotNull World world, @NotNull Random random, @NotNull Chunk chunk) {
        SimpleChunkLocation scl = new SimpleChunkLocation(chunk);
        Collection<SimpleLocation> changes = cache.remove(scl);
        if (changes != null) {
            // TerraformGeneratorPlugin.logger.info("[PhysicsUpdaterPopulator] Detected anomalous generation by NMS on " + scl + ". Running repairs on " + changes.size() + " blocks");
            for (SimpleLocation entry : changes) {
                Block target = world.getBlockAt(entry.getX(), entry.getY(), entry.getZ());
                // Set block physics by calling setBlockData
                // Note that this should not be used for complex blocks.
                BlockData old = target.getBlockData();
                target.setType(Material.AIR);
                target.setBlockData(old, true);
            }
        }
    }

    @EventHandler
    public void onWorldUnload(@NotNull WorldUnloadEvent event) {
        TerraformGeneratorPlugin.logger.info("[PhysicsUpdaterPopulator] Flushing repairs for "
                                             + event.getWorld()
                                                    .getName()
                                             + " ("
                                             + cache.size()
                                             + " chunks in cache)");

        int processed = 0;
        for (SimpleChunkLocation scl : Set.copyOf(cache.keySet())) {
            if (!scl.getWorld().equals(event.getWorld().getName())) {
                continue;
            }
            Runnable apply = () -> {
                Collection<SimpleLocation> changes = cache.remove(scl);
                if (changes == null) return;
                for (SimpleLocation entry : changes) {
                    Block target = event.getWorld().getBlockAt(entry.getX(), entry.getY(), entry.getZ());
                    BlockData old = target.getBlockData();
                    target.setType(Material.AIR);
                    target.setBlockData(old, true);
                }
            };
            if (FoliaCompat.isFolia()) {
                FoliaCompat.runRegion(TerraformGeneratorPlugin.get(), event.getWorld(), scl.getX(), scl.getZ(), apply);
            } else {
                apply.run();
            }

            processed++;
            if (processed % 20 == 0) {
                TerraformGeneratorPlugin.logger.info("[PhysicsUpdaterPopulator] Processed "
                                                     + processed
                                                     + " more chunks");
            }
        }
    }

}
