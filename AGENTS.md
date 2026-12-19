# AGENTS.md — RegionBlockACL (`Shamanalle` WorldGuard Addon)

## Project Identity
- **Project Name:** `RegionBlockACL`
- **GitHub / Maven Identity:** Author `Shamanalle`, `maven_group=com.kasper.regionblockacl`, license `MIT`.
- **Target Ecosystem:** `Paper · Spigot · Purpur · Folia` **`1.20.4 – 26.4.1`** (Java 21 bytecode, `depend: [WorldGuard]`, `folia-supported: true`).
- **Modular Layout:**
  - `:common` — pure-Java ACL rule engine (`ALLOW_ALL`, `DENY_GUESTS`, `OWNER_ONLY`, `WHITELIST`), permission limit resolver (`regionblockacl.limit.<N>`), SQLite/YAML `RuleStorage`, and JUnit 5 test suite.
  - `:bukkit` — WorldGuard region hooks, 1-to-1 physical block canonicalization, anti-bypass protection listeners, interactive particle/GUI UX (`/rgblock`), configurable Visual WorldGuard Flags GUI (`/rgflags`), soft shop-plugin hooks, and Public API.
- **Build System:** Groovy Gradle (`settings.gradle`, `build.gradle`, `gradle.properties` with `org.gradle.configureondemand=true` + Gradle Wrapper `gradlew` / `gradlew.bat`, matching `Shamanalle` repos).
- **Reference Sources:** `reference/src/` (`RegionBlockAccessManager.java`, `RegionFlagsMenuManager.java`), `reference/_shared/`. Never edit `reference/`.

## Hard Architectural Invariants
1. **1-to-1 Physical Block Canonicalization:**
   - Double chests, Copper Chests (`Tag.COPPER_CHESTS` on 1.21.9+), double doors (`Bisected`), beds, trapdoors, gates, levers, buttons, redstone/copper lamps, barrels, shulker boxes, and lecterns MUST canonicalize to a single deterministic coordinate key!
2. **Airtight Anti-Bypass Security for All 4 Access Modes:**
   - `ALLOW_ALL`: Opens block to guests inside a private region WITHOUT overriding higher-priority foreign regions, and **protects books inside lecterns** from theft!
   - `DENY_GUESTS`: Blocks non-members even when region flags have `use: allow` or `chest-access: allow`.
   - `OWNER_ONLY`: Blocks non-owners (including region members!) from opening, breaking block OR its supporting block, placing hoppers underneath, draining via hoppers/hopper-minecarts, attaching an adjacent chest to form a double chest, pushing/pulling via pistons, and harvesting via explosions!
   - `WHITELIST` (Unique CurseForge/Modrinth upgrade!): Per-block trusted player list configurable in Shift+RMB GUI without adding players to the entire region!
3. **Configurable Blacklists, Limits & Visual Flags GUI (`flags-gui.yml`):**
   - Remove hardcoded `ADRASTEYA` worlds/ranks/shops; replace with configurable `allowed-worlds`/`blocked-worlds`/`blocked-regions`/`blocked-materials`, dynamic `regionblockacl.limit.<N>`, optional chest-shop compatibility hooks (QuickShop-Hikari / ChestShop / sign-shop), and `Component.translatable(material.translationKey())` so block names auto-localize into EVERY Minecraft client language!
4. **Shamanalle Git / Changelog / Store Rules (`CLAUDE.md`):**
   - ZERO `Co-Authored-By` / AI trailers in commits/PRs.
   - Player-facing `CHANGELOG.md` only.
   - Bilingual `README.md` + `README.ru.md` (`docs/images/social-preview.png`, shields.io badges, 2x2 screenshot table), `CONTRIBUTING.md`, `LICENSE` (MIT), `.github/publish.json` (`modrinth`, `curseforge_plugin`, `hangar`) and workflows (`build.yml`, `ingame.yml`, `compat-26.yml`, `compat-bukkit.yml`, `release.yml`, `publish.yml`).

## Verification Gates
- `./gradlew clean :common:test :bukkit:shadowJar` succeeds with 0 errors and 0 warnings.
- JUnit 5 tests cover block canonicalization, 4-mode access evaluation, permission limit resolution, SQLite/YAML rule persistence, and brand-leak/i18n parity.
