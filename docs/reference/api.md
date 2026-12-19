---
title: API
description: Use RexJobs from your own plugin.
sidebar:
  order: 4
---

Add `softdepend: [RexJobs]` to your plugin.yml.

```java
RexJobsAPI jobs = RexJobsAPI.get();
if (jobs != null) {
    // Pays every job of the player that lists SHOP_SELL diamond, with boosters and level scaling.
    jobs.reportAction(player, "SHOP_SELL", "diamond", amount);
    int level = jobs.getLevel(player.getUniqueId(), "miner");
}
```

Events: `JobJoinEvent`, `JobLeaveEvent` (cancellable), `JobPaymentEvent` (change or cancel pay), `JobLevelUpEvent`, `JobPrestigeEvent`.

Shops and auction houses can pay jobs for sales by reporting `SHOP_SELL`, `SHOP_BUY` or `AUCTION_SELL` with the item key as the target. Any other action name works too, as long as a job file lists it.
