package me.rexsystems.rexJobs.menu;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.util.TextParser;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.function.Consumer;

/**
 * A three-row yes/no menu.
 */
public final class ConfirmMenu extends Menu {

    private ConfirmMenu(RexJobs plugin, ConfigurationSection cfg, String question, JobDefinition job,
                        Consumer<Player> yes, Consumer<Player> no) {
        super(3, TextParser.parse(Messages.fill(cfg.getString("title", "{question}"), "question", question)));
        ConfigurationSection confirm = cfg.getConfigurationSection("confirm");
        ConfigurationSection cancel = cfg.getConfigurationSection("cancel");
        if (confirm != null) {
            set(confirm.getInt("slot", 11), MenuItems.item(confirm, Material.LIME_CONCRETE, Map.of()), (p, c) -> {
                plugin.settings().sound("click").play(p);
                yes.accept(p);
            });
        }
        if (cancel != null) {
            set(cancel.getInt("slot", 15), MenuItems.item(cancel, Material.RED_CONCRETE, Map.of()), (p, c) -> {
                plugin.settings().sound("click").play(p);
                no.accept(p);
            });
        }
        if (job != null) {
            set(cfg.getInt("info.slot", 13), MenuItems.item(MenuItems.material(job.icon(), Material.PAPER),
                    job.displayName(), job.description(), Map.of()), null);
        }
    }

    public static void open(RexJobs plugin, Player player, String question, JobDefinition job,
                            Consumer<Player> yes, Consumer<Player> no) {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("menus.confirm");
        if (cfg == null) {
            yes.accept(player);
            return;
        }
        new ConfirmMenu(plugin, cfg, question, job, yes, no).open(player);
    }
}
