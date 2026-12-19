package me.rexsystems.rexJobs.protection;

import me.rexsystems.rexJobs.RexJobs;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Knows which blocks players placed, so breaking them never pays. The set for each chunk is stored in the chunk
 * itself, so it survives restarts and needs no database. A chunk's set is read once and cached while the chunk is
 * loaded, then written back when the chunk unloads or on the periodic flush.
 */
public final class PlacedBlockTracker {

    private record ChunkId(UUID world, long key) {
    }

    private static final class Entry {
        final SortedIntSet set;
        boolean dirty;

        Entry(SortedIntSet set) {
            this.set = set;
        }
    }

    private final RexJobs plugin;
    private final NamespacedKey key;
    private final Map<ChunkId, Entry> cache = new ConcurrentHashMap<>();

    public PlacedBlockTracker(RexJobs plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "placed");
    }

    private boolean enabled() {
        return plugin.settings().placedBlocks();
    }

    public void mark(Block block) {
        if (!enabled()) {
            return;
        }
        Entry entry = entry(block.getChunk());
        synchronized (entry) {
            if (entry.set.size() >= plugin.settings().maxTrackedPerChunk()) {
                return;
            }
            if (entry.set.add(pack(block))) {
                entry.dirty = true;
            }
        }
    }

    public boolean isPlaced(Block block) {
        if (!enabled()) {
            return false;
        }
        Entry entry = entry(block.getChunk());
        synchronized (entry) {
            return entry.set.contains(pack(block));
        }
    }

    /**
     * Forgets the block and says whether a player had placed it.
     */
    public boolean consume(Block block) {
        Entry entry = entry(block.getChunk());
        synchronized (entry) {
            if (entry.set.remove(pack(block))) {
                entry.dirty = true;
                return true;
            }
            return false;
        }
    }

    public void unmark(Block block) {
        consume(block);
    }

    /**
     * Moves the mark with a block pushed by a piston.
     */
    public void move(Block from, Block to) {
        if (consume(from)) {
            mark(to);
        }
    }

    public void onUnload(Chunk chunk) {
        Entry entry = cache.remove(id(chunk));
        if (entry != null) {
            write(chunk, entry);
        }
    }

    /**
     * Writes every changed chunk. On Folia each chunk is written on the thread that owns it.
     */
    public void flush(boolean now) {
        for (Map.Entry<ChunkId, Entry> mapEntry : cache.entrySet()) {
            Entry entry = mapEntry.getValue();
            synchronized (entry) {
                if (!entry.dirty) {
                    continue;
                }
            }
            World world = Bukkit.getWorld(mapEntry.getKey().world());
            if (world == null) {
                cache.remove(mapEntry.getKey());
                continue;
            }
            long chunkKey = mapEntry.getKey().key();
            int chunkX = (int) chunkKey;
            int chunkZ = (int) (chunkKey >> 32);
            Runnable task = () -> {
                if (world.isChunkLoaded(chunkX, chunkZ)) {
                    write(world.getChunkAt(chunkX, chunkZ), entry);
                }
            };
            if (now) {
                try {
                    task.run();
                } catch (Throwable ignored) {
                    // On Folia shutdown this thread may not own the chunk; the chunk unload will write it instead.
                }
            } else {
                Bukkit.getRegionScheduler().execute(plugin, world, chunkX, chunkZ, task);
            }
        }
    }

    private void write(Chunk chunk, Entry entry) {
        int[] values;
        synchronized (entry) {
            if (!entry.dirty) {
                return;
            }
            values = entry.set.toArray();
            entry.dirty = false;
        }
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        if (values.length == 0) {
            pdc.remove(key);
        } else {
            pdc.set(key, PersistentDataType.INTEGER_ARRAY, values);
        }
    }

    private Entry entry(Chunk chunk) {
        return cache.computeIfAbsent(id(chunk), id -> {
            int[] stored = chunk.getPersistentDataContainer().get(key, PersistentDataType.INTEGER_ARRAY);
            return new Entry(new SortedIntSet(stored));
        });
    }

    private static ChunkId id(Chunk chunk) {
        return new ChunkId(chunk.getWorld().getUID(), BlockPositions.chunkKey(chunk.getX(), chunk.getZ()));
    }

    private static int pack(Block block) {
        return BlockPositions.pack(block.getX(), block.getY(), block.getZ());
    }

    public int cachedChunks() {
        return cache.size();
    }
}
