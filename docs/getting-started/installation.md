---
title: Installation
description: Install RexJobs.
sidebar:
  order: 1
---

1. Install Java 21 and Paper, Purpur or Folia 1.21 or newer.
2. Install Vault and an economy plugin (EssentialsX, CMI, ...) so jobs pay money. Without them jobs still give XP and levels.
3. Optional: install PlaceholderAPI for placeholders.
4. Drop `RexJobs.jar` into `plugins/` and restart.

On first start RexJobs creates `config.yml`, `data.db` (SQLite) and twelve job files in `jobs/`. Job files are only copied once, so deleting one removes that job for good.

To use MySQL or MariaDB, fill in `settings.storage.mysql`, run `/jobs admin migrate mysql` to copy everyone over, then set `type: mysql` and restart.
