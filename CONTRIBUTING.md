# Contributing to RegionBlockACL

Thank you for your interest in contributing to **RegionBlockACL**!

## Development Setup

- **JDK:** Java 21 (bytecode target `21`).
- **Build System:** Groovy Gradle (`gradlew` / `gradlew.bat`).
- **Modules:**
  - `:common` — Pure-Java ACL evaluation engine, block canonicalization logic, permission limit resolver, storage backends (SQLite WAL & YAML), and JUnit 5 unit tests.
  - `:bukkit` — Bukkit/Spigot/Paper/Purpur/Folia runtime integration, WorldGuard hooks, anti-bypass listeners, `/rgblock` & `/rgflags` GUIs, soft shop/Vault integrations, and the Public Developer API.

### Building and Testing Locally

```bash
./gradlew clean :common:test :bukkit:shadowJar
```

The shaded plugin JAR is produced at `bukkit/build/libs/RegionBlockACL-<version>.jar`.

## Guidelines

1. **Cross-Version & Platform Compatibility (`1.20.4 – 26.3`):**
   - Support **Paper, Spigot, Purpur, and Folia** cleanly.
   - Avoid hard references to version-specific enum constants (use safe lookup helpers and string sound keys like `"minecraft:ui.button.click"`).
   - Schedule all player, world, and global tasks through the Folia-aware scheduler abstraction.
   - Keep pure Spigot compatibility intact (do not import Paper-only Adventure APIs in shared listeners or GUIs).

2. **Security Invariants:**
   - Every physical multi-block structure (double chests, Copper Chests, double doors, beds) must resolve to one canonical anchor coordinate.
   - Protect `OWNER_ONLY` and `WHITELIST` blocks against non-owner breaking, support-block removal, hoppers, hopper minecarts, adjacent chest/door merging, pistons, explosions, and liquids.
   - Never allow `ALLOW_ALL` to override a higher-priority foreign region or let guests steal books from lecterns.

3. **Localization (`lang/en_US.yml` & `lang/ru_RU.yml`):**
   - `bukkit/src/main/resources/lang/en_US.yml` is the master language file.
   - Every added, renamed, or removed key must be mirrored in `lang/ru_RU.yml` so both files maintain 100% key parity.

4. **Changelog & Pull Requests:**
   - Keep `CHANGELOG.md` strictly focused on player- and server-owner-visible changes in plain sentences.
   - Open an issue first for major feature changes so we can align on design before implementation.
   - Make sure `./gradlew clean :common:test :bukkit:shadowJar` passes with zero warnings before submitting your PR.
