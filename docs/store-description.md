# Store pages / Страницы на площадках

The Modrinth project page is `docs/modrinth.md`: the whole page in English, with the Russian translation collapsed in a `<details>` block at the end. The *Modrinth page* workflow (`.github/workflows/modrinth-page.yml`) uploads `docs/modrinth.md`, the `**Name:**` and `**Summary:**` lines below, and the gallery in `docs/gallery.json` to Modrinth on every change pushed to `main` (needs `MODRINTH_TOKEN` with *Write projects* scope), and uploads `docs/hangar.md` to PaperMC Hangar when `"hangar"` in `.github/publish.json` and `HANGAR_TOKEN` (`edit_page` permission) are set.

For **CurseForge (Bukkit Plugins)**:
- Paste `docs/curseforge-plugin.html` into the Description editor in source view (`<>`). Every `<img>` in it comes from `docs/images/curseforge/` and is strictly `<= 840 px` wide (under CurseForge's 850 px rejection limit).
- Upload `docs/images/icon.png` (`512×512`) as the project avatar.
- Upload the 5 framed `1440×810` cards from `docs/images/gallery/` into the **Images** tab and set `cover.png` as the primary/featured image (do not paste `cover.png` into the Description — CurseForge already shows the primary image above it).
- Re-render all banners and gallery cards anytime with `python docs/gallery/render.py`.

Страница проекта на Modrinth — `docs/modrinth.md`: вся страница на английском, а русский перевод свёрнут в `<details>` в конце. Workflow *Modrinth page* (`.github/workflows/modrinth-page.yml`) обновляет `docs/modrinth.md`, `**Name:**`, `**Summary:**` и галерею `docs/gallery.json` на Modrinth при каждом пуше в `main`, а также страницу на PaperMC Hangar из `docs/hangar.md`.

Для **CurseForge (раздел Bukkit Plugins)**:
- Вставьте `docs/curseforge-plugin.html` в редактор описания в режиме исходного кода (`<>`). Все изображения в нём лежат в `docs/images/curseforge/` и имеют фактическую ширину строго `<= 840 px` (ниже лимита CurseForge 850 px).
- Загрузите `docs/images/icon.png` (`512×512`) как иконку проекта.
- Загрузите 5 оформленных карточек `1440×810` из `docs/images/gallery/` во вкладку **Images** и выберите `cover.png` как главную обложку.

---

## English

**Name:** WorldGuard: Region Block Access & Flags GUI

**Technical plugin name (`plugin.yml` / JAR):** `RegionBlockACL` (`RegionBlockACL-<version>.jar`)

**Slugs:** CurseForge Bukkit Plugin `worldguard-region-block-access` (or `region-block-acl`) · Modrinth `region-block-acl` · Hangar `RegionBlockACL`

**Summary:** Per-block WorldGuard access control (Allow All, Deny Guests, Owner Only, Whitelist), airtight anti-bypass locks, and a 33-flag Visual Flags GUI with Vault pricing. Paper, Purpur, Folia & Spigot 1.20.4–26.4.1.

**Hangar summary (≤ 120 chars):** Per-block WorldGuard ACL, whitelists, anti-bypass locks & 33-flag Visual Flags GUI with Vault pricing (1.20.4–26.4.1).

**Categories:**
- **CurseForge (Bukkit Plugins):** Admin Tools (primary), Anti-Griefing Tools, Mechanics
- **Modrinth:** Management, Utility, Mechanics
- **PaperMC Hangar:** Admin Tools, Protection

**Environment:** server-side only (Modrinth: *Client: unsupported, Server: required*). Vanilla clients join with nothing installed.

**Relations / Dependencies:**
- **Required Dependency:** WorldGuard (`worldguard`)
- **Optional Dependency:** Vault (`vault`, for optional per-flag economy costs in `/rgflags`), QuickShop-Hikari / ChestShop (automatic chest-shop protection compatibility)

**License:** MIT.

**Links:** source `https://github.com/Shamanalle/region-block-acl`, issues `https://github.com/Shamanalle/region-block-acl/issues`, changelog `https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md`.

**Icon:** `docs/images/icon.png` (512×512).

**Gallery (`docs/images/gallery/`):** `cover.png` (primary/featured), `card-acl.png`, `card-whitelist.png`, `card-particles.png`, `card-flags.png` (all `1440×810`, `< 1 MiB` each).

## Русский

**Название на площадках:** WorldGuard: Region Block Access & Flags GUI

**Краткое описание** (на площадках на английском, строка `**Summary:**` выше — 208 символов, укладывается в лимит 250 у CurseForge и 256 у Modrinth). Перевод: Точечный контроль доступа к отдельным блокам WorldGuard (Allow All, Deny Guests, Owner Only, Whitelist), полная защита от обходов и визуальное GUI на 33 флага с оплатой через Vault. Paper, Purpur, Folia и Spigot 1.20.4–26.4.1.

**Категории:** CurseForge — Admin Tools (основная), Anti-Griefing Tools, Mechanics; Modrinth — Management, Utility, Mechanics; Hangar — Admin Tools, Protection.

**Окружение:** только серверное (Modrinth: *Client: unsupported, Server: required*). Ванильным клиентам ничего устанавливать не нужно.

**Зависимости:**
- **Обязательная:** WorldGuard
- **Опциональные:** Vault (для стоимости переключения флагов в `/rgflags`), QuickShop-Hikari / ChestShop (автоматическая совместимость с магазинами на сундуках)

**Лицензия:** MIT.

**Ссылки:** исходники `https://github.com/Shamanalle/region-block-acl`, issues `https://github.com/Shamanalle/region-block-acl/issues`, список изменений `https://github.com/Shamanalle/region-block-acl/blob/main/CHANGELOG.md`.

**Иконка:** `docs/images/icon.png` (512×512).

**Галерея (`docs/images/gallery/`):** `cover.png` (главная), `card-acl.png`, `card-whitelist.png`, `card-particles.png`, `card-flags.png`.
