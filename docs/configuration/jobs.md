---
title: Writing jobs
description: Job files in plugins/RexJobs/jobs/.
sidebar:
  order: 2
---

Each file in `jobs/` is one job. The file name is the job id (`miner.yml` is `/jobs join miner`): lower case letters, digits and dashes.

```yaml
display-name: "<#c0c0c0>⛏ Miner"
description:
  - "<gray>Dig into stone and ores."
icon: iron_pickaxe
order: 1                 # position in the menu
permission: ""           # optional permission to join
requirements:            # optional: other job levels needed first
  digger: 10
# max-level, xp-curve, income-formula, xp-formula and disabled-worlds override config.yml for this job

actions:
  break:
    stone: "0.10 1"              # money xp
    "#diamond_ores": "10 45"     # a vanilla tag
    "*_ore": {money: 1, xp: 5}   # a pattern, long form
    "*": "0.01 0"                # anything not listed

rewards:
  "25":
    money: 2000
    commands: ["lp user {player} permission set kit.miner"]
    message: "<gold>Kit unlocked!"
  every-10:
    money: 250

perks:
  haste:
    type: effect          # a lasting potion effect
    name: "Haste I"
    level: 20
    effect: haste
    amplifier: 0
  lucky:
    type: double-drops    # percent chance to double drops of blocks this job pays for
    name: "Lucky Strike"
    level: 10
    chance: "min(25, level * 0.25)"
```

## Actions

| Action | Target |
|---|---|
| `break`, `place`, `harvest` | Block (`stone`, `#logs`) |
| `kill`, `breed`, `tame`, `shear`, `milk` | Entity (`zombie`, `cow`) |
| `fish`, `craft`, `smelt`, `eat` | Item (`cod`, `iron_ingot`) |
| `enchant` | Enchantment (`sharpness`), pay times its level |
| `brew` | Ingredient (`nether_wart`), pay per potion |
| `shop_sell`, `shop_buy`, `auction_sell`, or any name | Reported by other plugins through the API |

A target set to `"0 0"` pays nothing, which is handy to exclude one block from a tag or `*`.
