package me.rexsystems.rexJobs;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import me.rexsystems.rexJobs.api.RexJobsAPI;
import me.rexsystems.rexJobs.command.JobsCommand;
import me.rexsystems.rexJobs.config.ConfigManager;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.config.Settings;
import me.rexsystems.rexJobs.data.SqlStorage;
import me.rexsystems.rexJobs.data.StorageExecutor;
import me.rexsystems.rexJobs.economy.VaultHook;
import me.rexsystems.rexJobs.listener.ActionListener;
import me.rexsystems.rexJobs.listener.PlayerListener;
import me.rexsystems.rexJobs.listener.ProtectionListener;
import me.rexsystems.rexJobs.menu.MenuListener;
import me.rexsystems.rexJobs.papi.RexJobsPlaceholders;
import me.rexsystems.rexJobs.protection.AfkTracker;
import me.rexsystems.rexJobs.protection.PlacedBlockTracker;
import me.rexsystems.rexJobs.service.BoosterService;
import me.rexsystems.rexJobs.service.DisplayService;
import me.rexsystems.rexJobs.service.JobService;
import me.rexsystems.rexJobs.service.LeaderboardService;
import me.rexsystems.rexJobs.service.PaymentService;
import me.rexsystems.rexJobs.service.PerkService;
import me.rexsystems.rexJobs.service.PlayerManager;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import org.bstats.bukkit.Metrics;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class RexJobs extends JavaPlugin {

    /** bStats plugin id. 0 until one is registered for RexJobs; metrics stay off while it is 0. */
    private static final int BSTATS_PLUGIN_ID = 36147;
    private static final long SECOND = 20L;
    private static final long MINUTE = SECOND * 60L;

    private ConfigManager configManager;
    private StorageExecutor storage;
    private PlayerManager players;
    private BoosterService boosters;
    private JobService jobs;
    private PaymentService payments;
    private DisplayService display;
    private LeaderboardService leaderboards;
    private PerkService perks;
    private PlacedBlockTracker placed;
    private AfkTracker afk;
    private ActionListener actionListener;
    private final List<ScheduledTask> tasks = new ArrayList<>();

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        configManager.load();

        SqlStorage sql = createStorage(settings().storageType());
        try {
            sql.init();
        } catch (Exception ex) {
            getLogger().severe("Could not open " + settings().storageType() + " storage: " + ex.getMessage());
            getLogger().severe("RexJobs is disabled. Check settings.storage in config.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        this.storage = new StorageExecutor(sql, getLogger());
        this.players = new PlayerManager(this, storage);
        this.boosters = new BoosterService(this, storage);
        this.jobs = new JobService(this);
        this.payments = new PaymentService(this);
        this.display = new DisplayService(this);
        this.leaderboards = new LeaderboardService(this, storage);
        this.perks = new PerkService(this);
        this.placed = new PlacedBlockTracker(this);
        this.afk = new AfkTracker(this);
        this.actionListener = new ActionListener(this);
        boosters.load();

        var pm = getServer().getPluginManager();
        pm.registerEvents(actionListener, this);
        pm.registerEvents(new ProtectionListener(this), this);
        pm.registerEvents(new PlayerListener(this), this);
        pm.registerEvents(new MenuListener(this), this);

        JobsCommand command = new JobsCommand(this);
        PluginCommand pluginCommand = getCommand("jobs");
        if (pluginCommand != null) {
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }

        if (pm.getPlugin("PlaceholderAPI") != null) {
            new RexJobsPlaceholders(this).register();
        }
        RexJobsAPI.init(this);

        // After a /reload, players already online need their data.
        for (Player player : getServer().getOnlinePlayers()) {
            players.ensureLoaded(player);
            afk.active(player.getUniqueId());
        }

        startTasks();
        if (BSTATS_PLUGIN_ID > 0) {
            new Metrics(this, BSTATS_PLUGIN_ID);
        }

        // Economy plugins often register late, so check once the server has started.
        SchedulerUtils.runSyncLater(this, () -> {
            if (!VaultHook.available()) {
                getLogger().warning("No Vault economy found. Jobs give XP and levels, but no money.");
            }
            leaderboards.refresh();
        }, 40L);

        getLogger().info("RexJobs enabled with " + configManager.jobs().size() + " jobs ("
                + settings().storageType() + " storage).");
    }

    private void startTasks() {
        Settings settings = settings();
        long pay = SECOND * settings.paymentIntervalSeconds();
        tasks.add(SchedulerUtils.runSyncRepeating(this, payments::flush, pay, pay));
        tasks.add(SchedulerUtils.runSyncRepeating(this, display::tick, SECOND, SECOND));
        tasks.add(SchedulerUtils.runSyncRepeating(this, boosters::tick, SECOND * 5, SECOND * 5));
        tasks.add(SchedulerUtils.runSyncRepeating(this, perks::tick, SECOND * 5, SECOND * 5));
        long save = MINUTE * settings.saveIntervalMinutes();
        tasks.add(SchedulerUtils.runSyncRepeating(this, players::saveChanged, save, save));
        tasks.add(SchedulerUtils.runSyncRepeating(this, () -> placed.flush(false), MINUTE * 5, MINUTE * 5));
        tasks.add(SchedulerUtils.runSyncRepeating(this, actionListener::cleanup, MINUTE, MINUTE));
        long top = MINUTE * settings.leaderboardRefreshMinutes();
        tasks.add(SchedulerUtils.runSyncRepeating(this, leaderboards::refresh, top, top));
    }

    private void stopTasks() {
        for (ScheduledTask task : tasks) {
            if (task != null) {
                task.cancel();
            }
        }
        tasks.clear();
    }

    @Override
    public void onDisable() {
        stopTasks();
        RexJobsAPI.init(null);
        if (payments != null) {
            payments.flush();
        }
        if (placed != null) {
            placed.flush(true);
        }
        if (players != null) {
            players.saveAllBlocking();
        }
        for (Player player : getServer().getOnlinePlayers()) {
            if (display != null) {
                display.clear(player);
            }
        }
        if (storage != null) {
            storage.shutdown(15);
        }
        getLogger().info("RexJobs disabled.");
    }

    public void reloadPlugin() {
        configManager.load();
        boosters.applySettings();
        stopTasks();
        startTasks();
        leaderboards.refresh();
    }

    /**
     * A storage of the given type built from the current settings. Not opened yet.
     */
    public SqlStorage createStorage(String type) {
        Settings s = settings();
        if ("mysql".equalsIgnoreCase(type) || "mariadb".equalsIgnoreCase(type)) {
            return SqlStorage.mysql(s.mysqlHost(), s.mysqlPort(), s.mysqlDatabase(), s.mysqlUser(), s.mysqlPassword(),
                    s.mysqlParameters(), s.tablePrefix());
        }
        getDataFolder().mkdirs();
        return SqlStorage.sqlite(new File(getDataFolder(), "data.db"), s.tablePrefix());
    }

    public ConfigManager config() {
        return configManager;
    }

    public Settings settings() {
        return configManager.settings();
    }

    public Messages messages() {
        return configManager.messages();
    }

    public StorageExecutor storage() {
        return storage;
    }

    public PlayerManager players() {
        return players;
    }

    public BoosterService boosters() {
        return boosters;
    }

    public JobService jobs() {
        return jobs;
    }

    public PaymentService payments() {
        return payments;
    }

    public DisplayService display() {
        return display;
    }

    public LeaderboardService leaderboards() {
        return leaderboards;
    }

    public PerkService perks() {
        return perks;
    }

    public PlacedBlockTracker placed() {
        return placed;
    }

    public AfkTracker afk() {
        return afk;
    }
}
