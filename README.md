<div align="center">

![RegionBlockACL](docs/images/social-preview.png)

# WorldGuard: Region Block Access & Flags GUI (`RegionBlockACL`)

**English** · [Русский](README.ru.md)

**Per-Block WorldGuard Access Control, Trusted Player Whitelists, Anti-Bypass Locks & Multi-Page 33-Flag GUI**

[![Modrinth](https://img.shields.io/badge/Modrinth-plugin-1BD96A?logo=modrinth&logoColor=white)](https://modrinth.com/plugin/region-block-acl)
[![CurseForge Plugin](https://img.shields.io/badge/CurseForge-plugin-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/projects/1885512)
[![Hangar](https://img.shields.io/badge/Hangar-PaperMC-2196F3?logo=papermc&logoColor=white)](https://hangar.papermc.io/Shamanalle/RegionBlockACL)
[![GitHub Release](https://img.shields.io/github/v/release/Shamanalle/region-block-acl?logo=github&color=brightgreen&include_prereleases)](https://github.com/Shamanalle/region-block-acl/releases)
[![In-game tests](https://github.com/Shamanalle/region-block-acl/actions/workflows/ingame.yml/badge.svg)](https://github.com/Shamanalle/region-block-acl/actions/workflows/ingame.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.4%20%E2%80%93%2026.4.1-blue.svg)](#compatibility)
[![Platforms](https://img.shields.io/badge/Platforms-Paper%20%C2%B7%20Spigot%20%C2%B7%20Purpur%20%C2%B7%20Folia-7c8cff.svg)](#compatibility)
[![Java](https://img.shields.io/badge/Java-21-F97316.svg)](https://adoptium.net/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

</div>

---

**RegionBlockACL** is a standalone **WorldGuard** addon for Survival and SMP servers. It lets region owners fine-tune access on **individual physical blocks** inside their regions—opening a single public button, door, or lectern to guests, locking a personal chest from fellow region members, or sharing one barrel with trusted friends via a **per-block whitelist**—without ever creating messy child regions. It also ships with a fully configurable **54-slot Visual WorldGuard Flags GUI (`/rgflags`)** with optional **Vault** pricing.

---

## Contents

- [Screenshots](#screenshots)
- [Key Features](#key-features)
- [Compatibility](#compatibility)
- [Commands](#commands)
- [Permissions](#permissions)
- [Configuration](#configuration)
- [Developer API](#developer-api)
- [Questions and problems](#questions-and-problems)
- [Building from Source](#building-from-source)
- [License](#license)

---

## Screenshots

| Block Access Mode Editor (`/rgblock`) | Per-Block Whitelist Manager |
| :---: | :---: |
| ![Block ACL GUI](docs/images/block-acl-gui.png) | ![Whitelist GUI](docs/images/whitelist-gui.png) |
| **Interactive Particle Mode & Highlights** | **Visual WorldGuard Flags GUI (`/rgflags`)** |
| ![Particle Edit Mode](docs/images/particles-edit.png) | ![Visual Flags GUI](docs/images/flags-gui.png) |

---

## Key Features

### 1. Four Per-Block Access Modes (`/rgblock`)
- **`ALLOW_ALL` (Mint):** Opens a specific door, button, lever, gate, lectern, or container to guests inside a private region—**without** overriding higher-priority foreign regions, while automatically **preventing guests from stealing books out of lecterns**.
- **`DENY_GUESTS` (Coral):** Restricts a block to region owners and members even when the region has `use: allow` or `chest-access: allow`, blocking hopper-minecart draining as well.
- **`OWNER_ONLY` (Gold):** Personal vault lock for region owners only—inaccessible even to region members!
- **`WHITELIST` (Purple):** Grant specific players access to **just one block** through the Shift+RMB GUI or `/rgblock trust` without adding them to the entire WorldGuard region.

### 2. 1-to-1 Physical Block Canonicalization & Airtight Anti-Bypass
- Multi-block structures—**double chests, Copper Chests (`1.21.9+`), double doors, beds, trapdoors, fence gates, buttons, levers, barrels, shulker boxes, and lecterns**—always canonicalize to a single deterministic coordinate anchor and consume only **1 slot** of the owner's block limit.
- Full protection for `OWNER_ONLY` and `WHITELIST` blocks against:
  - Non-owner breaking of the block **or its supporting block** (underneath or behind walls/ceilings).
  - Placing hoppers underneath or pointing into the block, placing jukeboxes underneath locked chests (Minecraft `26.4` Jukebox Playlists), plus hopper and hopper-minecart item transfers.
  - Attaching an adjacent chest or door to merge/expand a protected block.
  - Piston pushing/pulling, explosions (TNT/creeper/block), and water/lava flow or bucket placement.
- **Soft Chest-Shop Compatibility:** Automatically detects and respects QuickShop-Hikari, ChestShop, and configurable sign-shop headers so shop chests cannot be tampered with.
- **Automatic Client Localization:** Block names use native translatable components so every player sees block names in their own Minecraft client language.

### 3. Configurable Multi-Page Visual WorldGuard Flags GUI (`/rgflags`)
- Driven 100% by `flags-gui.yml` with **33 survival-friendly WorldGuard flags** preconfigured across 2 clean pages (including farming, crop growth, farmland trampling, soil drying, mob spawning, water flow, sculk & mushroom growth, weather, time, greetings, and titles)—plus automatic support for **custom third-party WorldGuard flags** and unlimited extra pages!
- Smart region resolution: opens the highest-priority owned region under your feet, or displays a paginated region selector when you own multiple regions.
- Shows live flag states, **parent-region inheritance indicators**, cyclic weather & time presets, human-readable **24-hour clock formatting (`HH:MM`)** for custom `time-lock` tick values, double-click **Reset All** confirmation, and safe chat input for `greeting`, `farewell`, `greeting-title`, and `farewell-title` (with `|` title/subtitle splitting and `&k` obfuscation stripping).
- **Optional Vault Economy Hook:** Assign optional prices to any flag in `flags-gui.yml` (with free bypass for admins).

### 4. Production-Ready Architecture
- **Platforms:** Native **Paper, Spigot, Purpur, and Folia** (`1.20.4 – 26.4.1`, `folia-supported: true`, Java 21).
- **Storage:** High-concurrency **SQLite (WAL mode)** by default, or **YAML** storage—switchable in `config.yml`.
- **Dynamic Limits & Filters:** Grant custom per-region block quotas with `regionblockacl.limit.<N>`, configure allowed/blocked worlds, blocked regions, and blocked materials, and switch between built-in **English (`en_US`)** and **Russian (`ru_RU`)** locales.

---

## Compatibility

One universal plugin JAR (`RegionBlockACL-<version>.jar`) covers all supported platforms and Minecraft versions. Players use vanilla clients — nothing needs to be installed on the client.

| Server | Minecraft | Java | Dependencies |
| :--- | :---: | :---: | :--- |
| **Paper, Purpur** | `1.20.4 – 26.4.1` | Java 21 | **WorldGuard** (required); **Vault**, **QuickShop-Hikari**, **ChestShop** (optional) |
| **Folia** | `1.20.4 – 26.4.1` | Java 21 | Native `folia-supported: true`; **WorldGuard** (required) |
| **Spigot** | `1.20.4 – 26.4.1` | Java 21 | **WorldGuard** (required); **Vault**, **QuickShop-Hikari**, **ChestShop** (optional) |

Drop `RegionBlockACL-<version>.jar` into your server's `plugins/` folder alongside **WorldGuard**, restart, and customize `plugins/RegionBlockACL/config.yml` and `flags-gui.yml`.

---

## Commands

| Command | Aliases | Description | Permission |
| :--- | :--- | :--- | :--- |
| `/rgblock [on\|off\|toggle]` | `/blockacl`, `/rba` | Toggle interactive block ACL editor mode (RMB cycles mode, Shift+RMB opens GUI) | `regionblockacl.use` |
| `/rgblock list` | `/rgblock menu` | Open the 54-slot GUI listing all configured blocks in your current region | `regionblockacl.use` |
| `/rgblock show` | — | Highlight nearby configured blocks with color-coded particles for 15 seconds | `regionblockacl.use` |
| `/rgblock clear` | — | Remove all block rules in your current region (double-run confirmation) | `regionblockacl.use` |
| `/rgblock trust <add\|remove\|list> [player]` | — | Manage whitelisted players on the block you are looking at | `regionblockacl.use` |
| `/rgblock help` | — | Show interactive command help card | `regionblockacl.use` |
| `/rgflags [region\|cancel]` | `/regionflags`, `/rflags` | Open the Visual WorldGuard Flags GUI (auto-detects region under feet) | `regionblockacl.flags` |
| `/regionblockacl reload` | `/rbaadmin reload` | Reload `config.yml`, `flags-gui.yml`, language files, and storage | `regionblockacl.admin` |
| `/regionblockacl info` | `/rbaadmin info` | Display plugin version, active storage backend, and rule count | `regionblockacl.admin` |

---

## Permissions

| Permission | Default | Description |
| :--- | :---: | :--- |
| `regionblockacl.use` | `true` | Allows using `/rgblock` to manage per-block rules in owned regions |
| `regionblockacl.limit.<N>` | — | Sets the maximum configured blocks per region (highest positive `N` wins, e.g. `regionblockacl.limit.50`) |
| `regionblockacl.limit.unlimited` | `op` | Removes the per-region block rule limit |
| `regionblockacl.flags` | `true` | Allows opening the `/rgflags` Visual WorldGuard Flags GUI |
| `regionblockacl.flag.<flag>` | `op` | Unlocks toggling `<flag>` in `/rgflags` (e.g. `regionblockacl.flag.pvp`, `regionblockacl.flag.weather-lock`) |
| `regionblockacl.flag.*` | `op` | Unlocks all flags in `/rgflags` and bypasses Vault flag costs |
| `regionblockacl.bypass` | `op` | Bypasses all block ACL restrictions, region ownership checks, limits, and flag costs |
| `regionblockacl.admin` | `op` | Grants `/regionblockacl reload\|info` and full administrative access |

> **Tip:** When `gui.check-worldguard-permissions: true` is enabled in `flags-gui.yml` (the default), players who already have standard WorldGuard permissions (`worldguard.region.flag.flags.<flag>.*`, `.own.*`, or `.owner.*`) automatically unlock those flags in `/rgflags` too.

---

## Configuration

Example snippet from `plugins/RegionBlockACL/flags-gui.yml`:

```yaml
gui:
  size: 54
  border-material: ORANGE_STAINED_GLASS_PANE
  inner-material: GRAY_STAINED_GLASS_PANE
  reset-all-slot: 53
  check-worldguard-permissions: true
  charge-on-reset: false

flags:
  pvp:
    page: 1
    slot: 10
    kind: STATE
    icon: IRON_SWORD
    permission: regionblockacl.flag.pvp
    cost: 0.0

  weather-lock:
    page: 1
    slot: 40
    kind: WEATHER
    icon: LIGHTNING_ROD
    permission: regionblockacl.flag.weather-lock
    cost: 250.0

  greeting-title:
    page: 2
    slot: 10
    kind: TITLE
    icon: NAME_TAG
    permission: regionblockacl.flag.greeting-title
    cost: 500.0
```

General plugin settings (`language`, `storage.type`, `worlds`, `limits`, `behavior`, `gui`, and `integrations`) live in `plugins/RegionBlockACL/config.yml` and can be reloaded live with `/regionblockacl reload`.

---

## Developer API

Add `RegionBlockACL` as a `compileOnly` dependency and inspect or intercept block access rules:

```java
import com.kasper.regionblockacl.api.BlockRuleChangeEvent;
import com.kasper.regionblockacl.api.RegionBlockAclAPI;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.util.Optional;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class MyAddonListener implements Listener {

    public boolean canPlayerUseBlock(Player player, Block block) {
        RegionBlockAclAPI api = RegionBlockAclAPI.get();
        if (api == null) {
            return true;
        }
        Optional<BlockRule> rule = api.getRule(block);
        if (rule.isPresent()) {
            Boolean decision = api.evaluateAccess(player, block);
            return !Boolean.FALSE.equals(decision);
        }
        return true;
    }

    @EventHandler
    public void onRuleChange(BlockRuleChangeEvent event) {
        if (event.getAction() == BlockRuleChangeEvent.ChangeAction.REMOVE) {
            // Inspect or cancel per-block ACL changes
            BlockRule previous = event.getPreviousRule();
        }
    }
}
```

---

## Questions and problems

[Open an issue](https://github.com/Shamanalle/region-block-acl/issues/new/choose) with your Minecraft, server platform, WorldGuard, and RegionBlockACL versions and, if something went wrong, `logs/latest.log`.

---

## Building from Source

Requirements: **Java 21** and Git. See [CONTRIBUTING.md](CONTRIBUTING.md) for module layout and development guidelines.

```bash
git clone https://github.com/Shamanalle/region-block-acl.git
cd region-block-acl
./gradlew clean :common:test :bukkit:shadowJar
```

The ready-to-install plugin JAR is written to:

```text
bukkit/build/libs/RegionBlockACL-1.1.1.jar
```

---

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 Shamanalle.
