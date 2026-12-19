package me.rexsystems.rexJobs.menu;

import com.destroystokyo.paper.profile.PlayerProfile;
import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.data.TopEntry;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.service.LeaderboardService;
import me.rexsystems.rexJobs.util.TextParser;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.Map;

/**
 * Leaderboard menu for one job or the overall board, with buttons to switch.
 */
public final class TopMenu extends Menu {

    private TopMenu(RexJobs plugin, String board, ConfigurationSection cfg) {
        super(cfg.getInt("rows", 6), TextParser.parse(Messages.fill(cfg.getString("title", "Top {job}"),
                "job", name(plugin, board))));
        fill(MenuItems.filler(cfg.getString("filler")));
        List<Integer> slots = cfg.getIntegerList("entry-slots");
        List<TopEntry> entries = plugin.leaderboards().top(board);
        ConfigurationSection entryCfg = cfg.getConfigurationSection("entry");
        String prestigeFormat = plugin.getConfig().getString("menus.main.job.prestige-format", "");
        for (int i = 0; i < slots.size() && i < entries.size() && entryCfg != null; i++) {
            TopEntry entry = entries.get(i);
            String prestige = entry.prestige() > 0
                    ? Messages.fill(prestigeFormat, "prestige", String.valueOf(entry.prestige())) : "";
            ItemStack head = MenuItems.item(Material.PLAYER_HEAD, entryCfg.getString("name", "{player}"),
                    entryCfg.getStringList("lore"), MenuItems.tokens(
                            "rank", String.valueOf(i + 1),
                            "player", entry.name(),
                            "level", String.valueOf(entry.level()),
                            "prestige", prestige));
            if (head != null && head.getItemMeta() instanceof SkullMeta skull) {
                // A profile with id and name shows the skin without a blocking lookup.
                PlayerProfile profile = Bukkit.createProfile(entry.uuid(), entry.name());
                skull.setPlayerProfile(profile);
                head.setItemMeta(skull);
            }
            set(slots.get(i), head, null);
        }

        ConfigurationSection total = cfg.getConfigurationSection("total");
        if (total != null) {
            ItemStack item = MenuItems.item(total, Material.NETHER_STAR, Map.of());
            if (LeaderboardService.TOTAL.equals(board)) {
                MenuItems.glow(item);
            }
            set(total.getInt("slot", -1), item, (p, c) -> open(plugin, p, LeaderboardService.TOTAL));
        }
        List<Integer> selectors = cfg.getIntegerList("selector-slots");
        ConfigurationSection selector = cfg.getConfigurationSection("selector");
        List<JobDefinition> jobs = plugin.config().jobs();
        for (int i = 0; i < selectors.size() && i < jobs.size() && selector != null; i++) {
            JobDefinition job = jobs.get(i);
            ItemStack item = MenuItems.item(MenuItems.material(job.icon(), Material.PAPER),
                    selector.getString("name", "{display}"), selector.getStringList("lore"),
                    MenuItems.tokens("display", job.displayName()));
            if (job.id().equals(board)) {
                MenuItems.glow(item);
            }
            set(selectors.get(i), item, (p, c) -> open(plugin, p, job.id()));
        }
        ConfigurationSection back = cfg.getConfigurationSection("back");
        if (back != null) {
            set(back.getInt("slot", -1), MenuItems.item(back, Material.OAK_DOOR, Map.of()),
                    (p, c) -> JobsMenu.open(plugin, p));
        }
    }

    /**
     * @param board a job id, {@link LeaderboardService#TOTAL}, or {@code null} for the overall board
     */
    public static void open(RexJobs plugin, Player player, String board) {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("menus.top");
        if (cfg == null) {
            return;
        }
        String chosen = board == null ? LeaderboardService.TOTAL : board;
        plugin.settings().sound("click").play(player);
        new TopMenu(plugin, chosen, cfg).open(player);
    }

    static String name(RexJobs plugin, String board) {
        if (LeaderboardService.TOTAL.equals(board)) {
            return plugin.messages().raw("top-total-name");
        }
        JobDefinition job = plugin.config().job(board);
        return job == null ? board : job.displayName();
    }
}
