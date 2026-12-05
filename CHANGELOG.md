# Changelog

All notable changes to this project are documented in this file. Each version is written in English
first, then in Russian. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses [Semantic Versioning](https://semver.org/).

Все заметные изменения проекта записываются в этот файл. Каждая версия описана сначала на английском,
затем на русском.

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
