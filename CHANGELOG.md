# Changelog

All notable changes to **RegionBlockACL** are documented in this file.

## [1.0.0] - 2026-04-19

### Added
- **Per-Block Region Access Control (`/rgblock`):** Region owners can now override WorldGuard region flags for individual chests, Copper Chests, doors, trapdoors, gates, buttons, levers, barrels, shulker boxes, beds, workstations, and lecterns without creating child regions.
- **Four Block Access Modes:** Right-click blocks in editor mode to cycle between **Allow Everyone**, **Deny Guests**, **Owner Only**, and **Whitelist**, or press **Shift + Right-Click** to open the visual settings menu.
- **Per-Block Whitelist:** Grant specific players access to a single chest, door, or mechanism through the block menu or `/rgblock trust <add|remove|list> [player]` without adding them to the entire region.
- **Anti-Bypass Protection:** Locked and whitelisted blocks are protected against non-owner breaking, removing supporting blocks underneath or behind them, hopper and hopper-minecart item draining, attaching adjacent chests or doors, pistons, explosions, and liquids. Public lecterns allow guests to read books while preventing book theft.
- **Interactive Particles & Block Manager GUI:** Color-coded particles highlight configured blocks in editor mode or for 15 seconds with `/rgblock show`, while `/rgblock list` opens a paginated overview of all configured blocks in your region. Block names automatically appear in each player's selected Minecraft client language.
- **Visual WorldGuard Flags GUI (`/rgflags`):** Region owners can inspect and toggle WorldGuard flags—including state flags, weather lock, time presets, and chat or title greetings—through a 54-slot menu with parent-region inheritance indicators and double-click flag reset. Server owners can customize every flag, slot, icon, permission, and optional Vault cost in the flags menu configuration file.
- **Server Owner Controls & Integrations:** Added per-rank block limit permissions, world/region/block exclusion lists, built-in English and Russian translations, `/regionblockacl reload` and `/regionblockacl info`, automatic compatibility with chest shop plugins, and full support for Paper, Spigot, Purpur, and Folia on Minecraft 1.20.4 through 26.3.
