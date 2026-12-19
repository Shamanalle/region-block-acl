> **✔ Server-Side WorldGuard Addon — Vanilla Clients Welcome:** **RegionBlockACL** (*WorldGuard: Region Block Access & Flags GUI*) runs 100% on the server for **Paper, Spigot, Purpur, and Folia** (`1.20.4 – 26.4.1`, Java 21). Players need zero client mods, and block names automatically display in every player's own Minecraft client language.

In standard **WorldGuard**, sharing a single public button, door, or lectern—or locking a personal vault chest from fellow region members—forces players to create messy overlapping child regions. **RegionBlockACL** gives region owners surgical, one-click access control on **individual physical blocks**, plus a multi-page **54-slot Visual WorldGuard Flags GUI (`/rgflags`)**:

- **Four Per-Block Access Modes (`/rgblock`):** toggle editor mode, right-click any chest, Copper Chest (`1.21.9+`), door, trapdoor, gate, button, lever, barrel, shulker box, bed, workstation, or lectern to cycle modes—or press **Shift + Right-Click** to open the visual block menu:
  - **`ALLOW_ALL` (Mint):** opens one block to guests inside a private region without overriding higher-priority foreign regions, while automatically protecting lectern books from theft.
  - **`DENY_GUESTS` (Coral):** blocks non-members even when the region allows `use` or `chest-access`, and blocks hopper-minecart draining.
  - **`OWNER_ONLY` (Gold):** personal vault lock for region owners only—inaccessible even to region members.
  - **`WHITELIST` (Purple):** share a single block with specific trusted players via the Shift+RMB GUI or `/rgblock trust` without adding them to the entire region.
- **1-to-1 Block Canonicalization & Airtight Anti-Bypass:** double chests, Copper Chests, double doors, and beds canonicalize to a single coordinate anchor (consuming only 1 limit slot). Protected blocks resist non-owner breaking, support-block removal, hoppers and hopper minecarts, adjacent chest/door merging, pistons, explosions, and liquids—with built-in soft compatibility for **QuickShop-Hikari**, **ChestShop**, and sign shops.
- **Multi-Page 33-Flag Visual WorldGuard GUI (`/rgflags`):** ships with **33 survival-friendly WorldGuard flags** across 2 clean pages (including crop growth, farmland trampling, soil drying, mob spawning, water flow, sculk & mushroom growth, weather, time, greetings, and titles) plus automatic support for custom third-party flags, live parent-region inheritance indicators, human-readable 24-hour `HH:MM` custom time-lock formatting, double-click **Reset All**, and optional **Vault** flag pricing.
- **Production-Ready for SMP Servers:** SQLite (WAL mode) or YAML storage, rank-based limits (`regionblockacl.limit.<N>`), world/region/material filters, particle highlights (`/rgblock show`), paginated block overview (`/rgblock list`), built-in English (`en_US`) and Russian (`ru_RU`) translations, and a clean Public Developer API.

![Block ACL mode editor GUI for a single chest](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/card-acl.png)

![Per-block trusted player whitelist GUI](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/card-whitelist.png)

![Interactive particle edit mode highlighting Allow All, Owner Only, and Whitelist blocks](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/card-particles.png)

![Multi-page 33-flag Visual WorldGuard Flags GUI with optional Vault pricing](https://raw.githubusercontent.com/Shamanalle/region-block-acl/main/docs/images/gallery/card-flags.png)

Requires **WorldGuard**; **Vault** is optional (only needed if you enable per-flag costs in `flags-gui.yml`). One JAR covers **Paper, Spigot, Purpur, and Folia** on **Minecraft 1.20.4 – 26.4.1**.

[Source, commands & permissions](https://github.com/Shamanalle/region-block-acl) · [Changelog](https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md) · [Bugs and ideas](https://github.com/Shamanalle/region-block-acl/issues)

<details>
<summary>🇷🇺 Русский</summary>

> **✔ Серверный аддон к WorldGuard — подходит для ванильных клиентов:** **RegionBlockACL** (*WorldGuard: Region Block Access & Flags GUI*) полностью работает на стороне сервера (**Paper, Spigot, Purpur и Folia**, `1.20.4 – 26.4.1`, Java 21). Игрокам не нужны клиентские моды, а названия блоков автоматически отображаются на языке клиента Minecraft каждого игрока.

В обычном **WorldGuard**, чтобы открыть гостям одну кнопку, дверь или кафедру либо запереть личный сундук от участников региона, приходится создавать дочерние регионы. **RegionBlockACL** даёт владельцам регионов точечный контроль доступа к **отдельным физическим блокам**, а также многостраничное **54-слотовое визуальное GUI флагов WorldGuard (`/rgflags`)**:

- **Четыре режима доступа к блокам (`/rgblock`):** включите режим разметки и кликайте ПКМ по сундукам, медным сундукам (`1.21.9+`), дверям, люкам, калиткам, кнопкам, рычагам, бочкам, шалкерам, кроватям, рабочим станциям или кафедрам, либо нажмите **Shift + ПКМ** для открытия визуального меню:
  - **`ALLOW_ALL` (Мятный):** открывает блок для гостей внутри привата, не перекрывая более приоритетные чужие регионы и защищая книги на кафедрах от кражи.
  - **`DENY_GUESTS` (Коралловый):** закрывает блок от гостей даже при включённых флагах `use` или `chest-access` и блокирует вагонетки с воронкой.
  - **`OWNER_ONLY` (Золотой):** личный замок только для владельцев региона — недоступен даже участникам привата.
  - **`WHITELIST` (Фиолетовый):** выдаёт доступ к одному конкретному блоку выбранным игрокам через меню или `/rgblock trust`, не добавляя их в участники всего региона.
- **Канонизация 1-к-1 и полная защита от обходов:** двойные сундуки, медные сундуки, двойные двери и кровати занимают ровно 1 слот лимита. Защищённые блоки устойчивы к ломанию не-владельцами, разрушению опорных блоков, воронкам и вагонеткам с воронкой, присоединению соседнего сундука или двери, поршням, взрывам и жидкостям, а магазины **QuickShop-Hikari**, **ChestShop** и таблички-магазины автоматически защищены от вмешательства.
- **Многостраничное визуальное GUI на 33 флага WorldGuard (`/rgflags`):** 33 популярных выживальческих флага из коробки на 2 страницах (включая рост урожая, вытаптывание грядок, высыхание пашни, спавн мобов, течение воды, скалк и грибы, погоду, время суток с отображением `ЧЧ:ММ`, приветствия и титры) плюс сторонние кастомные флаги, отображение наследования от родительского региона, сброс двойным кликом и опциональная оплата через **Vault**.
- **Готово к SMP-серверам:** хранилище SQLite (WAL) или YAML, лимиты по правам (`regionblockacl.limit.<N>`), списки миров/регионов/блоков, подсветка частицами (`/rgblock show`), обзорное меню (`/rgblock list`), встроенные английский и русский переводы и API для разработчиков.

Требуется **WorldGuard**; **Vault** опционален (нужен только для платного переключения флагов в `flags-gui.yml`). Один JAR работает на **Paper, Spigot, Purpur и Folia** для **Minecraft 1.20.4 – 26.4.1**.

[Исходники, команды и права](https://github.com/Shamanalle/region-block-acl/blob/main/README.ru.md) · [Список изменений](https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md) · [Ошибки и идеи](https://github.com/Shamanalle/region-block-acl/issues)

</details>
