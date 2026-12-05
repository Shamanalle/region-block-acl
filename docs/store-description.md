# Store pages / Страницы на площадках

The Modrinth project page is `docs/modrinth.md`: the whole page in English, with the Russian translation collapsed in a `<details>` block at the end. The *Modrinth page* workflow (`.github/workflows/modrinth-page.yml`) uploads `docs/modrinth.md`, the `**Name:**` and `**Summary:**` lines below, and the gallery in `docs/gallery.json` to Modrinth on every change pushed to `main` (needs `MODRINTH_TOKEN` with *Write projects* scope), and uploads `docs/hangar.md` to PaperMC Hangar when `"hangar"` in `.github/publish.json` and `HANGAR_TOKEN` (`edit_page` permission) are set. For CurseForge Bukkit Plugins, open the description editor in source view (`<>`) and paste `docs/curseforge-plugin.html` (all embedded screenshots use `width="840"`, strictly under CurseForge's 850 px limit). All 4 gallery PNGs in `docs/gallery.json` are crisp `1120×625` truecolor screenshots strictly under 1 MiB each so they fit both CurseForge and Modrinth gallery limits.

Страница проекта на Modrinth — `docs/modrinth.md`: вся страница на английском, а русский перевод свёрнут в блок `<details>` в конце. Workflow *Modrinth page* (`.github/workflows/modrinth-page.yml`) выкладывает `docs/modrinth.md`, строки `**Name:**` и `**Summary:**` ниже, а также галерею из `docs/gallery.json` на Modrinth при каждом изменении в `main` (нужен секрет `MODRINTH_TOKEN` с правом *Write projects*), а также обновляет страницу на PaperMC Hangar из `docs/hangar.md`, если заданы `"hangar"` в `.github/publish.json` и секрет `HANGAR_TOKEN` (`edit_page`). На CurseForge (раздел Bukkit Plugins) вставьте `docs/curseforge-plugin.html` в редактор описания в режиме исходного кода (`<>`; все скриншоты используют `width="840"`, строго меньше лимита 850 px). Все 4 скриншота галереи в `docs/gallery.json` имеют разрешение `1120×625` и вес менее 1 МиБ каждый, поэтому подходят и для CurseForge, и для Modrinth.

---

## English

**Name:** RegionBlockACL: Per-Block WorldGuard Access & Flags GUI

**Slugs:** Modrinth `region-block-acl` · CurseForge Bukkit Plugin `region-block-acl` · Hangar `RegionBlockACL`

**Summary:** Per-block WorldGuard access control (Allow All, Deny Guests, Owner Only, Whitelist), airtight anti-bypass protection, and a configurable Visual Flags GUI with optional Vault pricing. Paper, Spigot, Purpur & Folia 1.20.4 - 26.3.

**Hangar summary (≤ 120 chars):** Per-block WorldGuard ACL, whitelists, anti-bypass protection & Visual Flags GUI with Vault pricing (1.20.4–26.3).

**Categories:**
- **Modrinth:** Management, Utility, Mechanics
- **CurseForge (Bukkit Plugins):** Admin Tools, Anti-Griefing Tools, Mechanics
- **PaperMC Hangar:** Admin Tools, Protection

**Environment:** server-side only (Modrinth: *Client: unsupported, Server: required*). Vanilla clients join with nothing installed.

**Dependencies:**
- **Required:** WorldGuard
- **Optional:** Vault (for optional per-flag economy costs in `/rgflags`), QuickShop-Hikari / ChestShop (automatic chest-shop protection compatibility)

**License:** MIT.

**Links:** source `https://github.com/Shamanalle/region-block-acl`, issues `https://github.com/Shamanalle/region-block-acl/issues`, changelog `https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md`.

**Icon:** `docs/images/icon.png` (512×512).

## Русский

**Название:** RegionBlockACL: Per-Block WorldGuard Access & Flags GUI

**Краткое описание** (на площадках на английском, строка `**Summary:**` выше, укладывается в лимит 250 у CurseForge и 256 у Modrinth). Перевод: Точечный контроль доступа к блокам WorldGuard (Allow All, Deny Guests, Owner Only, Whitelist), полная защита от обходов и настраиваемое визуальное GUI флагов с опциональной оплатой через Vault. Paper, Spigot, Purpur и Folia 1.20.4 - 26.3.

**Категории:** Management, Utility, Mechanics (CurseForge: Admin Tools, Anti-Griefing Tools, Mechanics; Hangar: Admin Tools, Protection).

**Окружение:** только серверное (Modrinth: *Client: unsupported, Server: required*). Ванильным клиентам ничего устанавливать не нужно.

**Зависимости:**
- **Обязательная:** WorldGuard
- **Опциональные:** Vault (для стоимости переключения флагов в `/rgflags`), QuickShop-Hikari / ChestShop (автоматическая совместимость с магазинами на сундуках)

**Лицензия:** MIT.

**Ссылки:** исходники `https://github.com/Shamanalle/region-block-acl`, issues `https://github.com/Shamanalle/region-block-acl/issues`, список изменений `https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md`.

**Иконка:** `docs/images/icon.png` (512×512).
