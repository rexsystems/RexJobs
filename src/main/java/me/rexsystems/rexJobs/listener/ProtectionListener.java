package me.rexsystems.rexJobs.listener;

import me.rexsystems.rexJobs.RexJobs;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the placed-block marks correct as the world changes, and tracks activity for AFK checks.
 */
public final class ProtectionListener implements Listener {

    private final RexJobs plugin;

    public ProtectionListener(RexJobs plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent event) {
        move(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent event) {
        move(event.getBlocks(), event.getDirection());
    }

    private void move(List<Block> blocks, BlockFace direction) {
        if (blocks.isEmpty() || !plugin.settings().placedBlocks()) {
            return;
        }
        // Read every mark first, then write, so blocks pushed into each other's spots don't lose marks.
        List<Block> marked = new ArrayList<>();
        for (Block block : blocks) {
            if (plugin.placed().consume(block)) {
                marked.add(block);
            }
        }
        for (Block block : marked) {
            plugin.placed().mark(block.getRelative(direction));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block block : event.blockList()) {
            plugin.placed().unmark(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block block : event.blockList()) {
            plugin.placed().unmark(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        plugin.placed().unmark(event.getBlock());
    }

    /**
     * A planted sapling or mushroom becomes a natural tree: its logs should pay.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        Location origin = event.getLocation();
        plugin.placed().unmark(origin.getBlock());
        for (BlockState state : event.getBlocks()) {
            plugin.placed().unmark(state.getBlock());
        }
    }

    /**
     * Lava meeting water makes stone without a player: a cobblestone generator. Those blocks count as placed.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        String type = event.getNewState().getType().getKey().getKey();
        if (plugin.settings().generatedBlocks().contains(type)) {
            plugin.placed().mark(event.getBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnload(ChunkUnloadEvent event) {
        plugin.placed().onUnload(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        // Water streams and pistons move AFK players around but never turn their head, so only turning counts.
        if (from.getYaw() != to.getYaw() || from.getPitch() != to.getPitch()) {
            plugin.afk().active(event.getPlayer().getUniqueId());
        }
    }
}
