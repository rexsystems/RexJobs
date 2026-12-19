package me.rexsystems.rexJobs.listener;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.config.Settings;
import me.rexsystems.rexJobs.protection.RecentKeys;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns game events into job actions. Every handler runs at MONITOR and ignores cancelled events, so protection
 * plugins (claims, WorldGuard) get the final say before anything pays.
 */
public final class ActionListener implements Listener {

    private final RexJobs plugin;
    private final NamespacedKey farmKey;
    private final RecentKeys recentBreaks = new RecentKeys(50_000);
    private final RecentKeys milked = new RecentKeys(10_000);
    private final Map<String, UUID> brewers = new ConcurrentHashMap<>();
    private final Map<String, Long> doubleDrops = new ConcurrentHashMap<>();

    public ActionListener(RexJobs plugin) {
        this.plugin = plugin;
        this.farmKey = new NamespacedKey(plugin, "farm");
    }

    // ---- Blocks -------------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Player player = event.getPlayer();
        Settings settings = plugin.settings();
        String target = name(block.getType());

        boolean crop = settings.fullGrowthCrops().contains(target);
        // Always forget the mark, even when nothing pays, so the spot is clean for the next block.
        boolean placed = plugin.placed().consume(block);
        recentBreaks.mark(posKey(block), System.currentTimeMillis(), settings.placeAfterBreakSeconds() * 1000L);

        if (crop) {
            if (!ripe(block.getBlockData())) {
                return;
            }
        } else if (placed && settings.placedBlocks()) {
            return;
        }
        boolean paid = plugin.payments().handle(player, "BREAK", target, 1, 1.0);
        if (paid && event.isDropItems() && player.getGameMode() != GameMode.CREATIVE
                && plugin.perks().rollDoubleDrops(player, target)) {
            doubleDrops.put(posKey(block), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent event) {
        if (doubleDrops.isEmpty()) {
            return;
        }
        Long marked = doubleDrops.remove(posKey(event.getBlock()));
        if (marked == null || System.currentTimeMillis() - marked > 2_000L) {
            return;
        }
        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            int doubled = stack.getAmount() * 2;
            if (doubled <= stack.getMaxStackSize()) {
                stack.setAmount(doubled);
                item.setItemStack(stack);
            } else {
                ItemStack extra = stack.clone();
                item.getWorld().dropItemNaturally(item.getLocation(), extra);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        Player player = event.getPlayer();
        plugin.placed().mark(block);
        if (recentBreaks.active(posKey(block), System.currentTimeMillis())) {
            return;
        }
        Material type = block.getType();
        String target = name(type);
        int delay = plugin.settings().placePayDelaySeconds();
        if (delay <= 0 || !plugin.settings().placedBlocks()) {
            plugin.payments().handle(player, "PLACE", target, 1, 1.0);
            return;
        }
        // Pay later, and only if the block is still there: placing and breaking in a loop earns nothing.
        Location location = block.getLocation();
        org.bukkit.Bukkit.getRegionScheduler().runDelayed(plugin, location, task -> {
            Block now = location.getBlock();
            if (now.getType() != type || !plugin.placed().isPlaced(now) || !player.isOnline()) {
                return;
            }
            SchedulerUtils.runForPlayer(plugin, player, () -> plugin.payments().handle(player, "PLACE", target, 1, 1.0));
        }, delay * 20L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHarvest(PlayerHarvestBlockEvent event) {
        plugin.payments().handle(event.getPlayer(), "HARVEST", name(event.getHarvestedBlock().getType()), 1, 1.0);
    }

    // ---- Mobs ---------------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (plugin.settings().farmSpawnReasons().contains(event.getSpawnReason().name())) {
            event.getEntity().getPersistentDataContainer().set(farmKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();
        if (killer == null || killer.equals(entity)) {
            return;
        }
        Settings settings = plugin.settings();
        if (settings.ignoreTamed() && entity instanceof Tameable tameable && tameable.isTamed()) {
            return;
        }
        if (settings.ignoreNamed() && !(entity instanceof Player) && entity.customName() != null) {
            return;
        }
        double multiplier = 1.0;
        if (entity.getPersistentDataContainer().has(farmKey, PersistentDataType.BYTE)) {
            multiplier = settings.farmMobMultiplier();
        }
        plugin.payments().handle(killer, "KILL", entityName(entity), 1, multiplier);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player) {
            plugin.payments().handle(player, "BREED", entityName(event.getEntity()), 1, 1.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (event.getOwner() instanceof Player player) {
            plugin.payments().handle(player, "TAME", entityName(event.getEntity()), 1, 1.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        plugin.payments().handle(event.getPlayer(), "SHEAR", entityName(event.getEntity()), 1, 1.0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMilk(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Entity entity = event.getRightClicked();
        String type = entityName(entity);
        if (!type.equals("cow") && !type.equals("mooshroom") && !type.equals("goat")) {
            return;
        }
        if (entity instanceof Animals animal && !animal.isAdult()) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getInventory().getItemInMainHand().getType() != Material.BUCKET) {
            return;
        }
        long now = System.currentTimeMillis();
        String key = entity.getUniqueId().toString();
        if (milked.active(key, now)) {
            return;
        }
        milked.mark(key, now, plugin.settings().milkCooldownSeconds() * 1000L);
        plugin.payments().handle(player, "MILK", type, 1, 1.0);
    }

    // ---- Items --------------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH && event.getCaught() instanceof Item item) {
            plugin.payments().handle(event.getPlayer(), "FISH", name(item.getItemStack().getType()),
                    item.getItemStack().getAmount(), 1.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack result = event.getRecipe().getResult();
        Material type = result.getType();
        if (type.isAir()) {
            return;
        }
        String target = name(type);
        ClickType click = event.getClick();
        if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            plugin.payments().handle(player, "CRAFT", target, result.getAmount(), 1.0);
            return;
        }
        // Shift-click crafts many at once and the event can't say how many, so count the items a tick later.
        int before = count(player, type);
        SchedulerUtils.runForPlayerLater(plugin, player, () -> {
            int crafted = count(player, type) - before;
            if (crafted > 0) {
                plugin.payments().handle(player, "CRAFT", target, crafted, 1.0);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSmelt(FurnaceExtractEvent event) {
        if (event.getItemAmount() > 0) {
            plugin.payments().handle(event.getPlayer(), "SMELT", name(event.getItemType()), event.getItemAmount(), 1.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        Player player = event.getEnchanter();
        for (Map.Entry<Enchantment, Integer> entry : event.getEnchantsToAdd().entrySet()) {
            plugin.payments().handle(player, "ENCHANT", entry.getKey().getKey().getKey(), entry.getValue(), 1.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpenBrewer(InventoryOpenEvent event) {
        if (event.getInventory() instanceof BrewerInventory brewer && brewer.getLocation() != null
                && event.getPlayer() instanceof Player player) {
            brewers.put(locKey(brewer.getLocation()), player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        UUID brewer = brewers.get(locKey(event.getBlock().getLocation()));
        if (brewer == null) {
            return;
        }
        Player player = plugin.getServer().getPlayer(brewer);
        ItemStack ingredient = event.getContents().getIngredient();
        if (player == null || ingredient == null) {
            return;
        }
        int potions = 0;
        for (int slot = 0; slot < 3; slot++) {
            ItemStack item = event.getContents().getItem(slot);
            if (item != null && !item.getType().isAir()) {
                potions++;
            }
        }
        if (potions > 0) {
            Player target = player;
            String what = name(ingredient.getType());
            int amount = potions;
            // The brewing stand may sit in another region than the player on Folia.
            SchedulerUtils.runForPlayer(plugin, target, () -> plugin.payments().handle(target, "BREW", what, amount, 1.0));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEat(PlayerItemConsumeEvent event) {
        plugin.payments().handle(event.getPlayer(), "EAT", name(event.getItem().getType()), 1, 1.0);
    }

    // ---- Helpers ------------------------------------------------------------------------------------------

    /**
     * Drops stale double-drop marks and recent-break entries. Runs every minute.
     */
    public void cleanup() {
        long now = System.currentTimeMillis();
        doubleDrops.values().removeIf(time -> now - time > 5_000L);
        recentBreaks.purge(now);
        milked.purge(now);
        if (brewers.size() > 5_000) {
            brewers.clear();
        }
    }

    private static boolean ripe(BlockData data) {
        return !(data instanceof Ageable ageable) || ageable.getAge() >= ageable.getMaximumAge();
    }

    private static int count(Player player, Material type) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == type) {
                total += item.getAmount();
            }
        }
        ItemStack cursor = player.getItemOnCursor();
        if (cursor.getType() == type) {
            total += cursor.getAmount();
        }
        return total;
    }

    static String name(Material material) {
        return material.getKey().getKey();
    }

    private static String entityName(Entity entity) {
        try {
            return entity.getType().getKey().getKey();
        } catch (RuntimeException noKey) {
            // Entities without a registry key (custom ones from other plugins).
            return entity.getType().name().toLowerCase(Locale.ROOT);
        }
    }

    static String posKey(Block block) {
        return block.getWorld().getName() + ':' + block.getX() + ':' + block.getY() + ':' + block.getZ();
    }

    private static String locKey(Location location) {
        return location.getWorld() == null ? "" : location.getWorld().getName() + ':' + location.getBlockX() + ':'
                + location.getBlockY() + ':' + location.getBlockZ();
    }

}
