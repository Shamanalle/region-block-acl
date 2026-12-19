# Contributing / Участие в разработке

**[English](#english)** · **[Русский](#русский)**

---

## English

### Setup

- **JDK 21**: runs Gradle and builds all modules (compiled with `--release 21` and `-Xlint:all`).
- Git.

```bash
git clone https://github.com/Shamanalle/region-block-acl.git
cd region-block-acl
./gradlew :common:test                         # fast: ACL matrix, canonicalization, limits, SQLite/YAML storage, i18n parity
./gradlew clean :common:test :bukkit:shadowJar # full build; ready-to-install JAR lands in bukkit/build/libs/
```

The shaded plugin JAR is produced at `bukkit/build/libs/RegionBlockACL-<version>.jar`.

### Where code lives

| Directory | Compiled into | Contains |
|---|---|---|
| `common/` | shaded into the plugin JAR (pure Java 21, zero Bukkit or WorldGuard imports) | 4-mode ACL engine (`AclEvaluator`, `AccessMode`, `AccessContext`, `AccessDecision`, `BlockRule`, `BlockCoord`), 1-to-1 physical block canonicalization (`BlockCanonicalizer`), permission limit resolver (`PermissionLimitResolver`), world/region/material policy (`WorldRegionPolicy`), SQLite WAL & YAML storage (`SqliteRuleStorage`, `YamlRuleStorage`), and JUnit 5 unit tests (`AclEvaluationMatrixTest`, `BlockCanonicalizerTest`, `PermissionLimitResolverTest`, `RuleStorageTest`, `BrandLeakAndI18nTest`) |
| `bukkit/` | `bukkit/build/libs/RegionBlockACL-<version>.jar` (Paper, Spigot, Purpur, Folia `1.20.4 – 26.4.1`) | plugin entrypoint (`RegionBlockAclPlugin`), WorldGuard hooks & anti-bypass listeners (`RegionBlockAccessManager`, `BukkitBlockCanonicalizer`, `WhitelistGuiManager`), configurable Visual WorldGuard Flags GUI (`RegionFlagsMenuManager`, `FlagsGuiConfig`, `RgFlagsCommand`), admin command (`AdminCommand`), Folia/Paper/Spigot adapters (`FoliaScheduler`, `PlatformUi`, `PaperPlatformUi`, `SpigotPlatformUi`, `ChatInputService`, `VersionCompat`, `WorldGuardCompat`), optional integrations (`VaultEconomyHook`, `ShopCompatibilityService`), Public API (`RegionBlockAclAPI`, `BlockRuleChangeEvent`), configs (`config.yml`, `flags-gui.yml`, `plugin.yml`), and translations (`lang/`) |
| `docs/` | GitHub, Modrinth, CurseForge, Hangar | store pages (`modrinth.md`, `curseforge-plugin.html`, `hangar.md`, `store-description.md`), gallery metadata (`gallery.json`), icon and screenshots (`images/`) |

### Compatibility & security guidelines

- **Cross-version & Folia support (`1.20.4 – 26.4.1`):** keep **Paper, Spigot, Purpur, and Folia** working from a single JAR. Schedule all player, region, and global tasks through `FoliaScheduler`, avoid hard references to version-specific enum constants (use `VersionCompat` and string sound keys), and keep pure Spigot compatibility intact without importing Paper-only Adventure APIs in shared listeners or GUIs.
- **Security invariants:** every multi-block structure (double chests, Copper Chests, double doors, beds) must resolve to one canonical coordinate. Protect `OWNER_ONLY` and `WHITELIST` blocks against non-owner breaking, support-block removal, hoppers, hopper minecarts, adjacent chest/door merging, pistons, explosions, and liquids. Never allow `ALLOW_ALL` to override a higher-priority foreign region or allow guests to steal books from lecterns.

### Translations

Language files live in `bukkit/src/main/resources/lang/`: `en_US.yml` (master) and `ru_RU.yml`. Every added, renamed, or removed key—and all `{placeholder}` tokens—must be mirrored in both files. `BrandLeakAndI18nTest` fails if any referenced key is missing, if the two files diverge, or if placeholders do not match.

### Documentation

The README is two files: `README.md` in English and `README.ru.md` in Russian. They share the same sections and are updated together. The rest of the documentation (`CHANGELOG.md`, this file, issue and pull request templates) is written in English first, followed by a complete Russian translation.

Release notes for GitHub, Modrinth, CurseForge, and Hangar are generated from `CHANGELOG.md` by `.github/scripts/release-notes.sh`. Keep `CHANGELOG.md` strictly player- and server-owner-facing: only plain sentences about what players and admins notice, without class names, config keys, tests, or CI/build internals.

Repository metadata (`.github/about.json`) and store pages (`docs/modrinth.md`, `docs/hangar.md`, `docs/store-description.md`, `docs/gallery.json`) are validated on pull requests and synced automatically on pushes to `main`.

---

## Русский

### Подготовка

- **JDK 21**: запускает Gradle и собирает все модули (компиляция с `--release 21` и `-Xlint:all`).
- Git.

```bash
git clone https://github.com/Shamanalle/region-block-acl.git
cd region-block-acl
./gradlew :common:test                         # быстро: матрица доступа, канонизация, лимиты, SQLite/YAML, переводы
./gradlew clean :common:test :bukkit:shadowJar # полная сборка; готовый JAR попадает в bukkit/build/libs/
```

Готовый JAR-файл плагина собирается по пути `bukkit/build/libs/RegionBlockACL-<версия>.jar`.

### Где какой код

| Папка | Куда попадает | Что внутри |
|---|---|---|
| `common/` | упаковывается в JAR плагина (чистая Java 21, без импортов Bukkit и WorldGuard) | движок 4 режимов доступа (`AclEvaluator`, `AccessMode`, `AccessContext`, `AccessDecision`, `BlockRule`, `BlockCoord`), канонизация составных блоков 1-к-1 (`BlockCanonicalizer`), расчёт лимитов по правам (`PermissionLimitResolver`), фильтры миров/регионов/материалов (`WorldRegionPolicy`), хранилища SQLite WAL и YAML (`SqliteRuleStorage`, `YamlRuleStorage`) и модульные тесты JUnit 5 (`AclEvaluationMatrixTest`, `BlockCanonicalizerTest`, `PermissionLimitResolverTest`, `RuleStorageTest`, `BrandLeakAndI18nTest`) |
| `bukkit/` | `bukkit/build/libs/RegionBlockACL-<версия>.jar` (Paper, Spigot, Purpur, Folia `1.20.4 – 26.4.1`) | точка входа плагина (`RegionBlockAclPlugin`), интеграция с WorldGuard и защита от обходов (`RegionBlockAccessManager`, `BukkitBlockCanonicalizer`, `WhitelistGuiManager`), настраиваемое визуальное GUI флагов (`RegionFlagsMenuManager`, `FlagsGuiConfig`, `RgFlagsCommand`), админ-команда (`AdminCommand`), адаптеры Folia/Paper/Spigot (`FoliaScheduler`, `PlatformUi`, `PaperPlatformUi`, `SpigotPlatformUi`, `ChatInputService`, `VersionCompat`, `WorldGuardCompat`), опциональные интеграции (`VaultEconomyHook`, `ShopCompatibilityService`), публичный API (`RegionBlockAclAPI`, `BlockRuleChangeEvent`), конфиги (`config.yml`, `flags-gui.yml`, `plugin.yml`) и переводы (`lang/`) |
| `docs/` | GitHub, Modrinth, CurseForge, Hangar | описания для площадок (`modrinth.md`, `curseforge-plugin.html`, `hangar.md`, `store-description.md`), метаданные галереи (`gallery.json`), иконка и скриншоты (`images/`) |

### Совместимость и безопасность

- **Кросс-версионность и Folia (`1.20.4 – 26.4.1`):** один JAR должен стабильно работать на **Paper, Spigot, Purpur и Folia**. Все задачи планируйте через `FoliaScheduler`, избегайте жёстких ссылок на enum-константы конкретных версий (используйте `VersionCompat` и строковые ключи звуков) и не импортируйте Paper-only Adventure API в общих слушателях и GUI.
- **Инварианты безопасности:** все составные блоки (двойные сундуки, медные сундуки, двойные двери, кровати) должны приводиться к одной канонической координате. Блоки `OWNER_ONLY` и `WHITELIST` обязаны быть защищены от ломания не-владельцами, разрушения опорных блоков, воронок, вагонеток с воронкой, присоединения соседних сундуков и дверей, поршней, взрывов и жидкостей. Режим `ALLOW_ALL` не должен перекрывать более приоритетные чужие регионы или позволять кражу книг с кафедр.

### Переводы

Файлы языков лежат в `bukkit/src/main/resources/lang/`: `en_US.yml` (основной) и `ru_RU.yml`. Каждый добавленный, переименованный или удалённый ключ — вместе со всеми плейсхолдерами `{placeholder}` — нужно зеркально обновить в обоих файлах. Тест `BrandLeakAndI18nTest` проверяет полное совпадение ключей, типов и плейсхолдеров.

### Документация

README состоит из двух файлов: `README.md` на английском и `README.ru.md` на русском с одинаковой структурой, которые обновляются вместе. Остальная документация (`CHANGELOG.md`, этот файл, шаблоны issue и pull request) пишется сначала на английском, затем полностью переводится на русский.

Описания релизов для GitHub, Modrinth, CurseForge и Hangar формируются из `CHANGELOG.md` скриптом `.github/scripts/release-notes.sh`. В `CHANGELOG.md` описываются только изменения, заметные игрокам и владельцам серверов: простыми фразами, без имён классов, ключей конфига, тестов и деталей CI/сборки.

Метаданные репозитория (`.github/about.json`) и страницы площадок (`docs/modrinth.md`, `docs/hangar.md`, `docs/store-description.md`, `docs/gallery.json`) автоматически проверяются в pull request и синхронизируются при отправке в `main`.
