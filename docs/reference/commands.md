---
title: Commands
description: Player and admin commands.
sidebar:
  order: 1
---

| Command | Description |
|---|---|
| `/jobs` | Open the jobs menu |
| `/jobs join <job>` | Join a job |
| `/jobs leave <job>` | Leave a job |
| `/jobs info <job>` | Pay table for a job |
| `/jobs stats [player]` | Levels and progress |
| `/jobs top [job\|total]` | Leaderboards |
| `/jobs prestige <job>` | Prestige at max level |
| `/jobs boosters` | Running boosters |
| `/jobs display [mode]` | `actionbar`, `bossbar`, `chat`, `none` |

Admin (`rexjobs.admin`), all working for offline players too:

| Command | Description |
|---|---|
| `/jobs admin reload` | Reload config and jobs |
| `/jobs admin join\|leave <player> <job>` | Force join or leave |
| `/jobs admin setlevel <player> <job> <level>` | Set a level |
| `/jobs admin addxp <player> <job> <amount>` | Give XP, with level-ups and rewards |
| `/jobs admin setprestige <player> <job> <n>` | Set prestige |
| `/jobs admin reset <player> [job]` | Wipe progress |
| `/jobs admin booster give <global\|player> <job\|all> <money\|xp\|both> <percent> <time>` | Start a booster, like `global all both 50 1h` |
| `/jobs admin booster list` / `remove <id\|all>` | Manage boosters |
| `/jobs admin migrate <sqlite\|mysql>` | Copy all data to the other storage |
