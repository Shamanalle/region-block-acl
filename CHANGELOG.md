# Changelog

All notable changes to this project are documented in this file. Each version is written in English
first, then in Russian. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses [Semantic Versioning](https://semver.org/).

Все заметные изменения проекта записываются в этот файл. Каждая версия описана сначала на английском,
затем на русском.

## [1.1.2] - 2026-12-22

### English

#### Fixed
- **Saved block rules no longer disappear after relogs, crashes, or restarts:** rules are now flushed to disk much faster (including immediately when a player disconnects or a world saves), safely merged into the main database file so abrupt host restarts or single-file backups cannot drop recent edits, and automatically recovered if fallback storage was ever used.
- **No accidental rule wiping during WorldGuard reloads or dynamic world loading:** temporarily unavailable worlds, reloading WorldGuard region managers, unloaded chunk borders, temporarily excluded worlds in config, or oxidizing Copper Bulbs can no longer erase existing saved block rules.
- **Reliable region ownership detection after relogging:** `/rgblock` and `/rgflags` now also match legacy name-based WorldGuard region owners in addition to UUIDs, and `/rgflags` always forces a full WorldGuard save after flag changes.
- **Block Trampling flag in `/rgflags` & cleaner Whitelist heads:** fixed the `block-trampling` flag mapping so all 33 default survival flags appear cleanly out of the box (existing configs using `trample-blocks` continue working automatically), and hid extra profile metadata lines on player heads in the Whitelist menu on Minecraft `1.21.5+`.

### Русский

#### Исправлено
- **Сохранённые правила блоков больше не пропадают после перезахода, краша или перезапуска:** изменения теперь сбрасываются на диск гораздо быстрее (включая немедленную запись при выходе игрока и сохранении мира), надёжно объединяются в основной файл базы при каждой записи и выключении сервера, а также автоматически восстанавливаются после временного резервного сохранения.
- **Исключено случайное удаление правил при перезагрузке WorldGuard или подгрузке миров:** временно недоступный мир, задержка инициализации WorldGuard, границы незагруженных чанков, временное отключение мира в конфиге или окисление медных ламп больше не могут стереть сохранённые правила блоков.
- **Надёжное определение владельца региона после перезахода:** `/rgblock` и `/rgflags` теперь дополнительно учитывают владельцев WorldGuard, записанных по нику (а не только по UUID), а `/rgflags` гарантированно сохраняет изменения флагов в файлы WorldGuard.
- **Флаг вытаптывания грядок в `/rgflags` и чистые подсказки голов в белом списке:** исправлено сопоставление флага `block-trampling`, чтобы все 33 флага выживания отображались из коробки (старые конфиги с `trample-blocks` продолжают работать автоматически), и скрыта лишняя служебная строка профиля на головах игроков в меню белого списка на Minecraft `1.21.5+`.

## [1.1.1] - 2026-04-19

### English

#### Added
- **Minecraft `26.4` & `26.4.1` support:** verified compatibility on Paper `26.4` with WorldGuard `7.0.22` and Java 25 across the full `1.20.4 – 26.4` universal JAR.
- **Anti-bypass protection for Minecraft `26.4` Jukebox Playlists:** non-owners can no longer place a jukebox directly underneath an **Owner Only** or **Whitelist** chest, trapped chest, or Copper Chest to pull music discs out of a locked container.

### Русский

#### Добавлено
- **Поддержка Minecraft `26.4` и `26.4.1`:** подтверждена полная совместимость на Paper `26.4` с WorldGuard `7.0.22` и Java 25 в рамках одного универсального JAR для `1.20.4 – 26.4`.
- **Защита от обхода через плейлисты проигрывателя в Minecraft `26.4`:** игроки без прав владельца больше не могут поставить проигрыватель прямо под закрытый сундук, сундук-ловушку или медный сундук в режимах **Только владелец** или **Белый список**, чтобы вытягивать из него пластинки.

## [1.1.0] - 2026-04-19

### English

#### Added
- **Multi-page Visual WorldGuard Flags GUI (`/rgflags`):** the flag editor now supports multiple pages with Previous / Next navigation buttons and a live page indicator in the region header, automatically hiding extra pages when everything fits on one screen.
- **7 new survival WorldGuard flags out of the box (33 total):** added **Block Trampling** (`trample-blocks`), **Farmland Drying** (`soil-dry`), **Crop Growth** (`crop-growth`), **Mob Spawning** (`mob-spawning`), **Water Flow** (`water-flow`), **Sculk Spread** (`sculk-growth`), and **Mushroom Growth** (`mushroom-growth`) across two balanced pages, while moving the **Reset All** button to the bottom-right corner so the first page displays a full 28-flag grid.
- **Readable 24-hour clock display for custom time locks:** when a region uses a custom `time-lock` tick value (including relative offsets like `+6000`), `/rgflags` now displays it as a readable 24-hour clock time (`HH:MM`) instead of raw ticks.

#### Changed
- **Storefront branding for easier discovery:** the plugin is now listed on CurseForge, Modrinth, and Hangar as **WorldGuard: Region Block Access & Flags GUI** (the plugin JAR, commands, permissions, and data folder remain `RegionBlockACL` for seamless upgrades).
- **Faster rule lookups for third-party integrations:** added a quick check for other plugins to test whether a block has an active access rule before inspecting its full settings.

### Русский

#### Добавлено
- **Многостраничное визуальное GUI флагов WorldGuard (`/rgflags`):** редактор флагов теперь поддерживает несколько страниц с кнопками переключения «Назад / Вперёд» и индикатором текущей страницы в шапке региона, автоматически скрывая лишние страницы, если все флаги помещаются на одном экране.
- **7 новых выживальческих флагов WorldGuard из коробки (всего 33):** добавлены **Вытаптывание грядок** (`trample-blocks`), **Высыхание пашни** (`soil-dry`), **Рост урожая** (`crop-growth`), **Спавн мобов** (`mob-spawning`), **Течение воды** (`water-flow`), **Распространение скалка** (`sculk-growth`) и **Рост грибов** (`mushroom-growth`) на двух аккуратных страницах, а кнопка **Сбросить все флаги** перенесена в правый нижний угол, освобождая полную сетку на 28 флагов на первой странице.
- **Понятный 24-часовой формат времени для кастомного `time-lock`:** если на регионе задано нестандартное число тиков (включая относительные значения вроде `+6000`), меню `/rgflags` теперь показывает привычное время суток (`ЧЧ:ММ`) вместо сырых тиков.

#### Изменено
- **Удобное название на площадках для быстрого поиска:** на CurseForge, Modrinth и Hangar проект теперь публикуется под названием **WorldGuard: Region Block Access & Flags GUI** (имя JAR-файла, команды, права и папка данных `RegionBlockACL` не менялись — обновление полностью совместимо).
- **Ускоренная проверка правил для сторонних плагинов:** добавлена быстрая проверка наличия правила на блоке для интеграции с другими плагинами.

## [1.0.0] - 2026-04-19

### English

#### Added
- First release of **RegionBlockACL** for Paper, Spigot, Purpur, and Folia servers on Minecraft `1.20.4 – 26.3` (requires WorldGuard).
- **Per-block access control (`/rgblock`):** region owners can now override WorldGuard region flags on individual chests, Copper Chests (`1.21.9+`), double doors, trapdoors, fence gates, buttons, levers, barrels, shulker boxes, beds, workstations, and lecterns without creating child regions. Multi-block structures such as double chests, double doors, and beds count as a single block rule.
- **Four access modes:** in editor mode (`/rgblock`), right-click any supported block to cycle between **Allow Everyone**, **Deny Guests**, **Owner Only**, and **Whitelist**, or press **Shift + Right-Click** to open the visual settings menu.
- **Per-block whitelist:** grant specific players access to a single chest, door, or mechanism through the block menu or `/rgblock trust <add|remove|list> [player]` without adding them to the entire region.
- **Anti-bypass protection:** locked and whitelisted blocks are protected against non-owner breaking, removing the supporting block underneath or behind them, hopper and hopper-minecart item draining, attaching adjacent chests or doors, pistons, explosions, and liquids. Public lecterns allow guests to read books while preventing book theft.
- **Interactive particle highlights & overview menu:** color-coded particles highlight configured blocks in editor mode or for 15 seconds with `/rgblock show`, while `/rgblock list` opens a paginated menu of all configured blocks in your region. Block names appear automatically in each player's Minecraft client language.
- **Visual WorldGuard Flags GUI (`/rgflags`):** inspect and toggle 26 popular WorldGuard flags—including state flags, weather lock, time presets, and chat or title greetings—plus custom third-party WorldGuard flags in a 54-slot menu with parent-region inheritance indicators, double-click reset, and optional Vault pricing.
- **Server owner controls & integrations:** added per-rank block limit permissions, configurable world, region, and block exclusion lists, SQLite and YAML storage options, built-in English and Russian translations, `/regionblockacl reload` and `/regionblockacl info`, and automatic compatibility with QuickShop, ChestShop, and sign-based chest shops.

### Русский

#### Добавлено
- Первый релиз **RegionBlockACL** для серверов Paper, Spigot, Purpur и Folia на Minecraft `1.20.4 – 26.3` (требуется WorldGuard).
- **Точечный доступ к блокам (`/rgblock`):** владельцы регионов могут переопределять флаги WorldGuard для отдельных сундуков, медных сундуков (`1.21.9+`), двойных дверей, люков, калиток, кнопок, рычагов, бочек, шалкеров, кроватей, рабочих станций и кафедр без создания дочерних регионов. Составные блоки вроде двойных сундуков, двойных дверей и кроватей занимают ровно один слот лимита.
- **Четыре режима доступа:** в режиме разметки (`/rgblock`) правый клик по блоку переключает режимы **Открыт для всех**, **Закрыт для гостей**, **Только владелец** и **Белый список**, а **Shift + ПКМ** открывает визуальное меню настройки.
- **Белый список на блок:** выдавайте доступ к одному конкретному сундуку, двери или механизму выбранным игрокам через меню блока или команду `/rgblock trust <add|remove|list> [игрок]`, не добавляя их в участники всего региона.
- **Защита от обходов:** закрытые блоки и блоки с белым списком защищены от ломания не-владельцами, разрушения опорного блока под ними или сбоку, выкачивания предметов воронками и вагонетками с воронкой, присоединения соседнего сундука или двери, поршней, взрывов и жидкостей. Общедоступные кафедры позволяют гостям читать книги, но не дают их украсть.
- **Подсветка частицами и меню списка:** цветные частицы подсвечивают настроенные блоки в режиме разметки или на 15 секунд по команде `/rgblock show`, а `/rgblock list` открывает меню со списком всех отмеченных блоков региона. Названия блоков автоматически отображаются на языке клиента Minecraft каждого игрока.
- **Визуальное меню флагов WorldGuard (`/rgflags`):** просматривайте и переключайте 26 популярных флагов WorldGuard — включая логические флаги, фиксацию погоды, пресеты времени суток и приветствия в чате или на экране — а также сторонние кастомные флаги в 54-слотовом меню с отображением наследования от родительского региона, сбросом двойным кликом и опциональной оплатой через Vault.
- **Настройки для владельцев серверов и интеграции:** добавлены лимиты блоков через права, списки исключённых миров, регионов и блоков, выбор хранилища SQLite или YAML, встроенные английский и русский языки, команды `/regionblockacl reload` и `/regionblockacl info`, а также автоматическая совместимость с QuickShop, ChestShop и магазинами на табличках.
