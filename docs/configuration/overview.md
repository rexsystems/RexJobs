---
title: Settings
description: The settings in config.yml.
sidebar:
  order: 1
---

Every option in `config.yml` has a comment above it. The most important ones:

| Setting | Default | Meaning |
|---|---|---|
| `max-jobs` | 3 | Jobs a player can hold. Raise it per rank with `rexjobs.max.<n>`. |
| `payment-interval-seconds` | 3 | Money is collected and paid in one go this often. |
| `xp-curve` | `100 * level ^ 1.4 + 50` | XP from one level to the next. Variables: `level`, `prestige`. |
| `income-formula` | `base * (1 + (level - 1) * 0.02)` | Money per action. Level 51 pays twice level 1. |
| `xp-formula` | `base` | XP per action. |
| `join.rejoin-cooldown-minutes` | 30 | Wait before rejoining a job you left. |
| `leave.keep-progress` | true | Leaving keeps your level for when you return. |
| `prestige.money-bonus-percent` | 5 | Extra pay per prestige, in that job. |
| `caps.money-per-hour` | 0 | Most money a player earns per hour. 0 is no cap. |
| `boosters.stacking` | add | `add` sums boosters, `highest` keeps the biggest. |
| `boosters.permission-boosts` | vip, mvp | Permanent bonus for a permission. |
| `display.default` | actionbar | `actionbar`, `bossbar`, `chat` or `none`. |

Formulas support `+ - * / % ^`, parentheses and `min max pow sqrt abs floor ceil round log ln exp`. A wrong formula is reported in the console with the reason and the job is skipped; the rest still load.

Menus are under `menus:`. Every title, item, lore line and slot can be changed. Messages are under `messages:` and use MiniMessage or `&` colour codes.
