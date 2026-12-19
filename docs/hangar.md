A standalone **WorldGuard** addon for **Paper, Purpur, Folia and Spigot** (Minecraft `1.20.4 – 26.4.1`, Java 21) that gives region owners **per-block access control, per-block trusted player whitelists, airtight anti-bypass locks, and a multi-page 33-flag Visual WorldGuard Flags GUI (`/rgflags`) with optional Vault pricing.**

Players **need nothing installed** — vanilla clients join out of the box, and block names automatically render in each player's own Minecraft client language.

![WorldGuard: Region Block Access & Flags GUI overview](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/cover.png)

## Per-Block WorldGuard Access (`/rgblock`)

- **Four access modes** — enable editor mode with `/rgblock`, right-click any chest, Copper Chest (`1.21.9+`), door, trapdoor, fence gate, button, lever, barrel, shulker box, bed, workstation, or lectern to cycle modes, or press **Shift + Right-Click** to open the visual block menu:
  - **`ALLOW_ALL` (Mint):** opens a single block to guests inside a private region without overriding higher-priority foreign regions, while automatically preventing guests from stealing books out of lecterns.
  - **`DENY_GUESTS` (Coral):** restricts a block to owners and members even when `use: allow` or `chest-access: allow` is set on the region, and blocks hopper-minecart draining.
  - **`OWNER_ONLY` (Gold):** personal vault lock for region owners only — inaccessible even to fellow region members.
  - **`WHITELIST` (Purple):** grant specific trusted players access to just one block via the Shift+RMB GUI or `/rgblock trust` without adding them to the entire WorldGuard region.
- **1-to-1 physical block canonicalization & airtight anti-bypass** — double chests, Copper Chests, double doors, and beds canonicalize to a single coordinate anchor (consuming only 1 limit slot). Protected blocks resist non-owner breaking, support-block removal, hoppers and hopper minecarts, adjacent chest/door merging, pistons, explosions, and liquids.
- **Shop safety & live visual feedback** — soft compatibility hooks protect **QuickShop-Hikari**, **ChestShop**, and configurable sign shops; `/rgblock show` highlights nearby configured blocks with color-coded particles for 15 seconds, and `/rgblock list` opens a 54-slot paginated overview.

![Per-block access mode editor GUI (/rgblock)](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/card-acl.png)

## Multi-Page 33-Flag Visual WorldGuard GUI (`/rgflags`)

- **100% configurable in `flags-gui.yml`** — ships with **33 survival-friendly WorldGuard flags** across 2 clean pages (including crop growth, farmland trampling, soil drying, mob spawning, water flow, sculk & mushroom growth, weather, time, greetings, and titles), plus automatic support for custom third-party WorldGuard flags.
- **Smart region management** — auto-opens the highest-priority owned region under your feet (or shows a paginated selector when you own multiple regions), displays live states and **parent-region inheritance indicators**, formats custom `time-lock` ticks as readable 24-hour clock times (`HH:MM`), accepts chat/title greetings safely, and supports double-click **Reset All**.
- **Optional Vault economy pricing** — assign optional per-flag costs in `flags-gui.yml` (admins and `regionblockacl.flag.*` / `regionblockacl.bypass` toggle for free), and automatically honor existing WorldGuard flag permissions when enabled.

![Multi-page 33-flag Visual WorldGuard Flags GUI with optional Vault pricing](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/card-flags.png)

## Install

1. Install **WorldGuard** (required). **Vault** is optional (only needed for paid flag toggles in `/rgflags`).
2. Drop `RegionBlockACL-<version>.jar` into `plugins/` and start the server.
3. Configure storage (`SQLITE` WAL mode by default, or `YAML`), limits, filters, and language (`en_US` / `ru_RU`) in `plugins/RegionBlockACL/config.yml`, and customize flag pages/slots/prices in `flags-gui.yml`. Reload live with `/regionblockacl reload`.

- **Platforms:** Paper, Purpur, **Folia** (`folia-supported: true`), Spigot — one JAR for **Minecraft 1.20.4 – 26.4.1** (Java 21).
- **Key permissions:** `regionblockacl.use` (`true`), `regionblockacl.limit.<N>`, `regionblockacl.flags` (`true`), `regionblockacl.flag.<flag>` / `regionblockacl.flag.*`, `regionblockacl.bypass`, `regionblockacl.admin`.

**[All commands, permissions & configuration →](https://github.com/Shamanalle/region-block-acl#readme)** · [Changelog](https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md) · [Questions and problems](https://github.com/Shamanalle/region-block-acl#questions-and-problems) · [Report a bug](https://github.com/Shamanalle/region-block-acl/issues)

---

<details>
<summary><b>🇷🇺 Русский</b></summary>

Самостоятельный аддон к **WorldGuard** для **Paper, Purpur, Folia и Spigot** (Minecraft `1.20.4 – 26.4.1`, Java 21): **точечный контроль доступа к отдельным блокам, белые списки игроков на блок, полная защита от обходов и многостраничное 54-слотовое визуальное GUI на 33 флага WorldGuard (`/rgflags`) с опциональной оплатой через Vault.**

Игрокам **не нужно ничего устанавливать** — подходят обычные ванильные клиенты, а названия блоков автоматически переводятся на язык клиента Minecraft каждого игрока.

### Что получают игроки и владельцы серверов

- **Четыре режима доступа (`/rgblock`)** — `ALLOW_ALL` (открыт для гостей с защитой книг на кафедрах), `DENY_GUESTS` (закрыт от гостей даже при `use: allow` / `chest-access: allow`), `OWNER_ONLY` (только для владельцев региона, недоступен даже участникам) и `WHITELIST` (белый список доверенных игроков на один блок через Shift+ПКМ меню или `/rgblock trust`).
- **Канонизация 1-к-1 и защита от обходов** — двойные сундуки, медные сундуки (`1.21.9+`), двойные двери и кровати занимают 1 слот лимита; защищённые блоки защищены от ломания не-владельцами, разрушения опорных блоков, воронок и вагонеток с воронкой, присоединения соседних сундуков/дверей, поршней, взрывов и жидкостей, плюс мягкая совместимость с QuickShop-Hikari, ChestShop и табличками-магазинами.
- **Многостраничное визуальное GUI на 33 флага WorldGuard (`/rgflags`)** — 33 популярных флага на 2 страницах (включая рост урожая, вытаптывание грядок, высыхание пашни, спавн мобов, течение воды, скалк и грибы) + сторонние кастомные флаги, индикаторы наследования от родительского региона, пресеты погоды и 24-часового времени (`ЧЧ:ММ`), приветствия, сброс двойным кликом и опциональные цены через Vault.
- **Удобство администрирования** — хранилище SQLite (WAL) или YAML, лимиты по правам `regionblockacl.limit.<N>`, списки миров/регионов/блоков, встроенные английский и русский языки, `/regionblockacl reload` и публичный API.

**[Все команды, права и настройки →](https://github.com/Shamanalle/region-block-acl/blob/main/README.ru.md)** · [Список изменений](https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md) · [Сообщить об ошибке](https://github.com/Shamanalle/region-block-acl/issues)

</details>
