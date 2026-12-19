package me.rexsystems.rexJobs.menu;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.job.ActionReward;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.job.LevelReward;
import me.rexsystems.rexJobs.job.Perk;
import me.rexsystems.rexJobs.payment.Payment;
import me.rexsystems.rexJobs.service.DisplayService;
import me.rexsystems.rexJobs.util.Money;
import me.rexsystems.rexJobs.util.TextParser;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Everything a job pays for, with money and XP at the viewer's own level and boosters, plus perks and rewards.
 */
public final class InfoMenu extends Menu {

    /** One line of the pay table. */
    public record Entry(String action, String target, ActionReward reward) {
    }

    private InfoMenu(RexJobs plugin, Player player, JobDefinition job, int page, ConfigurationSection cfg) {
        super(cfg.getInt("rows", 6), TextParser.parse(Messages.fill(cfg.getString("title", "{job}"),
                "job", job.displayName())));
        fill(MenuItems.filler(cfg.getString("filler")));
        Messages messages = plugin.messages();
        PlayerData data = plugin.players().get(player);
        int level = data == null ? 1 : Math.max(1, data.level(job.id()));

        ConfigurationSection header = cfg.getConfigurationSection("header");
        if (header != null) {
            List<String> perks = new ArrayList<>();
            for (Perk perk : job.perks()) {
                String template = perk.unlocked(level) && data != null && data.isActive(job.id())
                        ? cfg.getString("perk-line-unlocked", "") : cfg.getString("perk-line", "");
                perks.add(Messages.fill(template, "name", perk.name(), "level", String.valueOf(perk.level())));
            }
            List<String> rewards = new ArrayList<>();
            job.levelRewards().forEach((lvl, reward) -> rewards.add(Messages.fill(cfg.getString("reward-line", ""),
                    "level", String.valueOf(lvl), "reward", describe(reward))));
            job.repeatingRewards().forEach((every, reward) -> rewards.add(Messages.fill(cfg.getString("reward-line", ""),
                    "level", "every " + every, "reward", describe(reward))));
            set(header.getInt("slot", 4), MenuItems.item(MenuItems.material(job.icon(), Material.PAPER),
                    header.getString("name", "{display}"), header.getStringList("lore"), MenuItems.tokens(
                            "display", job.displayName(),
                            "description", MenuItems.lines(job.description()),
                            "max", String.valueOf(job.maxLevel()),
                            "perks", MenuItems.lines(perks),
                            "rewards", MenuItems.lines(rewards.size() > 8 ? rewards.subList(0, 8) : rewards))), null);
        }

        List<Integer> slots = cfg.getIntegerList("entry-slots");
        List<Entry> entries = entries(job);
        int perPage = Math.max(1, slots.size());
        int pages = Math.max(1, (entries.size() + perPage - 1) / perPage);
        int current = Math.max(0, Math.min(page, pages - 1));
        ConfigurationSection entryCfg = cfg.getConfigurationSection("entry");
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= entries.size() || entryCfg == null) {
                break;
            }
            Entry entry = entries.get(index);
            Payment pay = plugin.payments().preview(player, job, entry.reward());
            String target = JobDefinition.WILDCARD.equals(entry.target()) ? messages.raw("any-target")
                    : MenuItems.pretty(entry.target());
            ItemStack item = MenuItems.item(icon(entry), entryCfg.getString("name", "{target}"),
                    entryCfg.getStringList("lore"), MenuItems.tokens(
                            "action", messages.action(entry.action()),
                            "target", target,
                            "money", Money.format(BigDecimal.valueOf(pay.money()), false),
                            "xp", DisplayService.number(pay.xp())));
            set(slots.get(i), item, null);
        }

        if (current > 0) {
            button(cfg, "previous", Material.ARROW, p -> open(plugin, p, job, current - 1));
        }
        if (current < pages - 1) {
            button(cfg, "next", Material.ARROW, p -> open(plugin, p, job, current + 1));
        }
        button(cfg, "back", Material.OAK_DOOR, p -> JobsMenu.open(plugin, p));
    }

    private void button(ConfigurationSection cfg, String key, Material fallback, java.util.function.Consumer<Player> action) {
        ConfigurationSection section = cfg.getConfigurationSection(key);
        if (section != null) {
            set(section.getInt("slot", -1), MenuItems.item(section, fallback, Map.of()), (p, c) -> action.accept(p));
        }
    }

    public static void open(RexJobs plugin, Player player, JobDefinition job, int page) {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("menus.info");
        if (cfg != null) {
            plugin.settings().sound("click").play(player);
            new InfoMenu(plugin, player, job, page, cfg).open(player);
        }
    }

    /**
     * Pay table entries, best paying first within each action.
     */
    public static List<Entry> entries(JobDefinition job) {
        List<Entry> out = new ArrayList<>();
        job.actions().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(action -> {
            List<Entry> part = new ArrayList<>();
            action.getValue().forEach((target, reward) -> part.add(new Entry(action.getKey(), target, reward)));
            part.sort(Comparator.comparingDouble((Entry e) -> -(e.reward().money() * 4 + e.reward().xp()))
                    .thenComparing(Entry::target));
            out.addAll(part);
        });
        return out;
    }

    private static String describe(LevelReward reward) {
        List<String> parts = new ArrayList<>();
        if (reward.money() > 0) {
            parts.add("<gold>" + Money.format(BigDecimal.valueOf(reward.money()), false));
        }
        if (!reward.commands().isEmpty()) {
            parts.add("<white>bonus");
        }
        return parts.isEmpty() ? "<gray>-" : String.join("<gray> + ", parts);
    }

    private static Material icon(Entry entry) {
        Material material = Material.matchMaterial(entry.target());
        if (material != null && material.isItem() && !material.isAir()) {
            return material;
        }
        if (material != null) {
            // Blocks without an item form, like crops: show what they drop or a seed.
            Material item = switch (entry.target()) {
                case "wheat" -> Material.WHEAT;
                case "carrots" -> Material.CARROT;
                case "potatoes" -> Material.POTATO;
                case "beetroots" -> Material.BEETROOT;
                case "cocoa" -> Material.COCOA_BEANS;
                case "sweet_berry_bush" -> Material.SWEET_BERRIES;
                default -> null;
            };
            if (item != null) {
                return item;
            }
        }
        Material egg = Material.matchMaterial(entry.target() + "_spawn_egg");
        if (egg != null) {
            return egg;
        }
        return switch (entry.action()) {
            case "KILL" -> Material.IRON_SWORD;
            case "FISH" -> Material.FISHING_ROD;
            case "ENCHANT" -> Material.ENCHANTED_BOOK;
            case "BREW" -> Material.BREWING_STAND;
            case "SHOP_SELL", "SHOP_BUY", "AUCTION_SELL" -> Material.EMERALD;
            default -> Material.PAPER;
        };
    }

}
