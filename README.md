<p align="center">
  <img src=".github/icon.png" alt="RexJobs" width="128">
</p>

# RexJobs

Jobs for Paper, Purpur and Folia. Players pick jobs like Miner, Farmer or Hunter, earn money and XP for the work they already do, level up, unlock perks, prestige, and climb the leaderboards. Built so it can't be farmed: blocks players place, cobblestone generators, spawner mobs and AFK setups pay nothing.

<p>
  <img src="https://img.shields.io/badge/Minecraft-1.21%2B-62B47A?style=for-the-badge" alt="Minecraft 1.21+">
  <img src="https://img.shields.io/badge/Java-21-blue?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/Folia-supported-8A2BE2?style=for-the-badge" alt="Folia supported">
</p>

## Features

- **12 ready jobs:** Miner, Woodcutter, Digger, Farmer, Hunter, Fisherman, Builder, Crafter, Enchanter, Brewer, Smelter and Rancher, balanced out of the box. One file per job in `plugins/RexJobs/jobs/`: copy a file to add a job, delete one to remove it.
- **17 actions:** break, place, kill, fish, craft (shift-click counts every item), smelt, enchant, brew, breed, tame, shear, harvest, milk, eat, plus shop and auction sales reported by other plugins.
- **Short configs:** vanilla tags like `"#logs"` or `"#diamond_ores"` and patterns like `"*_pickaxe"`, so one line covers every wood type, including ones added in future Minecraft versions.
- **Your own curves:** XP needed, income scaling and XP gain are formulas (`100 * level ^ 1.4 + 50`), set globally or per job.
- **Anti-exploit that survives restarts:** placed blocks are remembered inside the chunk and follow pistons; saplings that grow and ripe crops still pay; cobblestone generators, spawner/egg/portal mobs, AFK players (water-pushed included), place-and-break loops and milk spam earn nothing. Optional hourly earning caps keep a new economy healthy.
- **Perks:** lasting effects (Haste, Night Vision, Luck...) and double-drop chances that unlock by level.
- **Prestige:** at max level, start over for a lasting pay bonus, with broadcast and commands.
- **Boosters:** server-wide or personal, per job or all jobs, money, XP or both, timed and saved across restarts. Permanent boosts for ranks by permission.
- **Level rewards:** money, console commands and messages at any level, or every N levels.
- **Menus:** job browser with progress bars and live pay rates, a pay table for each job at your own level, leaderboards with player heads, confirm dialogs. Every text, item and slot is configurable.
- **Quiet payouts:** money is batched every few seconds, so economy plugins and chat stay calm. Players choose action bar, boss bar, chat or off.
- **Leaderboards** per job and overall, cached in memory.
- **Storage:** SQLite out of the box, MySQL/MariaDB for networks, all off the main thread. `/jobs admin migrate` copies everything across.
- **PlaceholderAPI**, **Vault**, a developer **API** with events, and **Folia** support.

## Requirements

- Java 21
- Paper, Purpur or Folia 1.21 or newer
- Vault and an economy plugin, for money (without them jobs still give XP and levels)
- PlaceholderAPI, for placeholders (optional)

## Install

1. Put `RexJobs.jar` in `plugins/`.
2. Restart the server.
3. Edit `plugins/RexJobs/config.yml` and the files in `plugins/RexJobs/jobs/`, then run `/jobs admin reload`.

## Commands

| Command | What it does |
|---|---|
| `/jobs` | Open the jobs menu |
| `/jobs join <job>` / `leave <job>` | Join or leave a job |
| `/jobs info <job>` | What a job pays, at your level |
| `/jobs stats [player]` | Levels and progress |
| `/jobs top [job]` | Leaderboards |
| `/jobs prestige <job>` | Prestige a job at max level |
| `/jobs boosters` | Boosters running now |
| `/jobs display <actionbar\|bossbar\|chat\|none>` | How earnings show |
| `/jobs admin ...` | Reload, set levels and XP, reset, boosters, migrate |

Aliases: `/job`, `/rexjobs`, `/rjobs`.

## Permissions

| Permission | Default | Description |
|---|---|---|
| `rexjobs.use` | everyone | Use /jobs, join and leave |
| `rexjobs.stats.others` | everyone | `/jobs stats <player>` |
| `rexjobs.admin` | op | Admin commands |
| `rexjobs.max.<n>` | - | Hold up to n jobs (the highest wins) |
| `rexjobs.max.unlimited` | - | No job limit |
| `rexjobs.boost.<group>` | - | Permanent boost from `permission-boosts` |
| `rexjobs.bypass.cooldown` | op | Rejoin a job right after leaving |
| `rexjobs.bypass.afk` | - | Keep earning while AFK |
| `<job permission>` | - | Set `permission:` in a job file to lock it |

## Placeholders

`<job>` is a job id like `miner`.

| Placeholder | Value |
|---|---|
| `%rexjobs_jobs%` | Active jobs, by name |
| `%rexjobs_jobs_count%` / `%rexjobs_max_jobs%` | Jobs held and the limit |
| `%rexjobs_total_level%` | Sum of levels of active jobs |
| `%rexjobs_level_<job>%` / `%rexjobs_prestige_<job>%` | Level and prestige |
| `%rexjobs_xp_<job>%` / `%rexjobs_xp_needed_<job>%` / `%rexjobs_xp_left_<job>%` | XP progress |
| `%rexjobs_progress_<job>%` / `%rexjobs_progressbar_<job>%` | Percent and a bar |
| `%rexjobs_joined_<job>%` | `true` or `false` |
| `%rexjobs_earned_<job>%` / `%rexjobs_earned_total%` | Money earned |
| `%rexjobs_money_boost_<job>%` / `%rexjobs_xp_boost_<job>%` | Current bonus percent |
| `%rexjobs_top_<job>_<rank>_name%` / `_level` / `_prestige` | Leaderboards (`total` for overall) |

## For developers

```java
RexJobsAPI jobs = RexJobsAPI.get();
if (jobs != null) {
    // Pays every job of the player that lists SHOP_SELL diamond, with boosters and level scaling.
    jobs.reportAction(player, "SHOP_SELL", "diamond", amount);
    int level = jobs.getLevel(player.getUniqueId(), "miner");
}
```

Events: `JobJoinEvent`, `JobLeaveEvent` (cancellable), `JobPaymentEvent` (change or cancel pay), `JobLevelUpEvent`, `JobPrestigeEvent`.

## License

AGPL-3.0. See [LICENSE](LICENSE).
