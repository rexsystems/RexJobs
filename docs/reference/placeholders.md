---
title: Placeholders
description: PlaceholderAPI tokens.
sidebar:
  order: 3
---

PlaceholderAPI has to be installed when RexJobs enables.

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
