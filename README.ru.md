<div align="center">

![RegionBlockACL](docs/images/social-preview.png)

# WorldGuard: Region Block Access & Flags GUI (`RegionBlockACL`)

[English](README.md) · **Русский**

**Точечный контроль доступа к блокам WorldGuard, белые списки, защита от обходов и GUI на 33 флага**

[![Modrinth](https://img.shields.io/badge/Modrinth-плагин-1BD96A?logo=modrinth&logoColor=white)](https://modrinth.com/plugin/region-block-acl)
[![CurseForge Plugin](https://img.shields.io/badge/CurseForge-плагин-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/projects/1885512)
[![Hangar](https://img.shields.io/badge/Hangar-PaperMC-2196F3?logo=papermc&logoColor=white)](https://hangar.papermc.io/Shamanalle/RegionBlockACL)
[![GitHub Release](https://img.shields.io/github/v/release/Shamanalle/region-block-acl?logo=github&color=brightgreen&include_prereleases)](https://github.com/Shamanalle/region-block-acl/releases)
[![In-game tests](https://github.com/Shamanalle/region-block-acl/actions/workflows/ingame.yml/badge.svg)](https://github.com/Shamanalle/region-block-acl/actions/workflows/ingame.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.4%20%E2%80%93%2026.4.1-blue.svg)](#совместимость)
[![Platforms](https://img.shields.io/badge/Platforms-Paper%20%C2%B7%20Spigot%20%C2%B7%20Purpur%20%C2%B7%20Folia-7c8cff.svg)](#совместимость)
[![Java](https://img.shields.io/badge/Java-21-F97316.svg)](https://adoptium.net/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

</div>

---

**RegionBlockACL** — самостоятельный аддон к **WorldGuard** для Survival и SMP-серверов. Он позволяет владельцам регионов настраивать доступ к **отдельным физическим блокам** внутри привата: открыть гостям конкретную кнопку, дверь или кафедру, запереть личный сундук даже от участников региона или поделиться одной бочкой с друзьями через **белый список на блок** — без создания дочерних регионов. В комплект также входит полностью настраиваемое **54-слотовое визуальное GUI флагов WorldGuard (`/rgflags`)** с опциональной оплатой через **Vault**.

---

## Содержание

- [Скриншоты](#скриншоты)
- [Основные возможности](#основные-возможности)
- [Совместимость](#совместимость)
- [Команды](#команды)
- [Права](#права)
- [Настройка](#настройка)
- [API для разработчиков](#api-для-разработчиков)
- [Вопросы и проблемы](#вопросы-и-проблемы)
- [Сборка из исходников](#сборка-из-исходников)
- [Лицензия](#лицензия)

---

## Скриншоты

| Редактор режимов доступа (`/rgblock`) | Белый список доверенных игроков |
| :---: | :---: |
| ![Block ACL GUI](docs/images/block-acl-gui.png) | ![Whitelist GUI](docs/images/whitelist-gui.png) |
| **Интерактивная разметка и подсветка частицами** | **Визуальное GUI флагов WorldGuard (`/rgflags`)** |
| ![Particle Edit Mode](docs/images/particles-edit.png) | ![Visual Flags GUI](docs/images/flags-gui.png) |

---

## Основные возможности

### 1. Четыре режима доступа к блокам (`/rgblock`)
- **`ALLOW_ALL` (Мятный):** Открывает конкретную дверь, кнопку, рычаг, калитку, кафедру или контейнер для гостей внутри привата — **не перекрывая** более приоритетные чужие регионы и **защищая книги на кафедрах от кражи**.
- **`DENY_GUESTS` (Коралловый):** Закрывает блок от гостей, даже если на всём регионе включены флаги `use: allow` или `chest-access: allow`, а также блокирует выкачивание вагонетками с воронкой.
- **`OWNER_ONLY` (Золотой):** Личный замок только для владельцев региона — недоступен даже участникам привата!
- **`WHITELIST` (Фиолетовый):** Выдаёт доступ к **одному конкретному блоку** выбранным игрокам через Shift+ПКМ меню или `/rgblock trust`, не добавляя их в участники всего региона.

### 2. Канонизация 1-к-1 и полная защита от обходов
- Двойные сундуки, **медные сундуки (`1.21.9+`)**, двойные двери, кровати, люки, калитки, кнопки, рычаги, бочки, шалкеры и кафедры всегда привязываются к одной канонической координате и занимают ровно **1 слот** лимита.
- Комплексная защита режимов `OWNER_ONLY` и `WHITELIST` от:
  - Ломания самого блока **или опорного блока** (под ним, сбоку или сверху) не-владельцами.
  - Установки воронок снизу или в сторону блока, установки проигрывателя под защищённый сундук (плейлисты проигрывателя в Minecraft `26.4`), а также передачи предметов воронками и вагонетками с воронкой.
  - Присоединения соседнего сундука или двери для расширения защищённого блока.
  - Передвижения поршнями, взрывов (ТНТ/криперы/блоки) и разлития жидкостей.
- **Совместимость с магазинами:** Мягкие хуки для QuickShop-Hikari, ChestShop и табличек-магазинов не дают затронуть торговые сундуки.
- **Автоперевод названий блоков:** Названия блоков передаются как нативные переводимые компоненты, поэтому каждый игрок видит их на языке своего клиента Minecraft.

### 3. Настраиваемое многостраничное визуальное GUI флагов WorldGuard (`/rgflags`)
- Полностью настраивается в `flags-gui.yml` с **33 популярными выживальческими флагами WorldGuard** на 2 страницах (включая рост урожая, вытаптывание грядок, высыхание пашни, спавн мобов, течение воды, скалк и грибы, погоду, время, приветствия и титры), а также автоматически поддерживает **сторонние кастомные флаги WorldGuard** и любое число страниц!
- Умный выбор региона: открывает приоритетный свой регион под ногами игрока или показывает меню выбора регионов со страницами.
- Отображает текущие значения, **индикатор наследования от родительского региона**, пресеты погоды и времени суток, понятный **24-часовой формат времени (`ЧЧ:ММ`)** для кастомных тиков `time-lock`, подтверждение полного сброса двойным кликом и безопасный ввод текста в чат для `greeting`, `farewell`, `greeting-title` и `farewell-title` (разделитель `|` для подзаголовка и вырезание `&k`).
- **Опциональная интеграция с Vault:** Назначайте цену переключения для любых флагов в `flags-gui.yml` (администраторы меняют флаги бесплатно).

### 4. Современная архитектура
- **Платформы:** Полная поддержка **Paper, Spigot, Purpur и Folia** (`1.20.4 – 26.4.1`, `folia-supported: true`, Java 21).
- **Хранилище:** Быстрая база **SQLite (режим WAL)** по умолчанию или **YAML** — на выбор в `config.yml`.
- **Гибкие лимиты и локализация:** Лимиты через права `regionblockacl.limit.<N>`, списки разрешённых/запрещённых миров, регионов и блоков, а также встроенные переводы **English (`en_US`)** и **Русский (`ru_RU`)**.

---

## Совместимость

Один универсальный JAR-файл (`RegionBlockACL-<версия>.jar`) работает на всех поддерживаемых платформах и версиях Minecraft. Игрокам достаточно обычного ванильного клиента — на клиент ничего ставить не нужно.

| Сервер | Minecraft | Java | Зависимости |
| :--- | :---: | :---: | :--- |
| **Paper, Purpur** | `1.20.4 – 26.4.1` | Java 21 | **WorldGuard** (обязательно); **Vault**, **QuickShop-Hikari**, **ChestShop** (опционально) |
| **Folia** | `1.20.4 – 26.4.1` | Java 21 | Нативно `folia-supported: true`; **WorldGuard** (обязательно) |
| **Spigot** | `1.20.4 – 26.4.1` | Java 21 | **WorldGuard** (обязательно); **Vault**, **QuickShop-Hikari**, **ChestShop** (опционально) |

Положите `RegionBlockACL-<версия>.jar` в папку `plugins/` сервера вместе с **WorldGuard**, перезапустите сервер и настройте `plugins/RegionBlockACL/config.yml` и `flags-gui.yml`.

---

## Команды

| Команда | Алиасы | Описание | Право |
| :--- | :--- | :--- | :--- |
| `/rgblock [on\|off\|toggle]` | `/blockacl`, `/rba` | Включить/выключить режим разметки (ПКМ меняет режим, Shift+ПКМ открывает меню) | `regionblockacl.use` |
| `/rgblock list` | `/rgblock menu` | Открыть 54-слотовый список всех настроенных блоков текущего региона | `regionblockacl.use` |
| `/rgblock show` | — | Подсветить настроенные блоки рядом цветными частицами на 15 секунд | `regionblockacl.use` |
| `/rgblock clear` | — | Сбросить все правила блоков в текущем регионе (подтверждение повторным вводом) | `regionblockacl.use` |
| `/rgblock trust <add\|remove\|list> [игрок]` | — | Управлять белым списком игроков для блока в прицеле | `regionblockacl.use` |
| `/rgblock help` | — | Показать справку по командам | `regionblockacl.use` |
| `/rgflags [регион\|cancel]` | `/regionflags`, `/rflags` | Открыть визуальный редактор флагов WorldGuard | `regionblockacl.flags` |
| `/regionblockacl reload` | `/rbaadmin reload` | Перезагрузить `config.yml`, `flags-gui.yml`, переводы и хранилище | `regionblockacl.admin` |
| `/regionblockacl info` | `/rbaadmin info` | Показать версию плагина, тип хранилища и количество правил | `regionblockacl.admin` |

---

## Права

| Право | По умолчанию | Описание |
| :--- | :---: | :--- |
| `regionblockacl.use` | `true` | Разрешает использовать `/rgblock` в своих регионах |
| `regionblockacl.limit.<N>` | — | Задаёт лимит настроенных блоков на регион (выбирается максимальное положительное `N`, например `regionblockacl.limit.50`) |
| `regionblockacl.limit.unlimited` | `op` | Снимает ограничение на количество отмеченных блоков |
| `regionblockacl.flags` | `true` | Разрешает открывать визуальное GUI флагов `/rgflags` |
| `regionblockacl.flag.<flag>` | `op` | Открывает конкретный флаг в `/rgflags` (например `regionblockacl.flag.pvp`, `regionblockacl.flag.weather-lock`) |
| `regionblockacl.flag.*` | `op` | Открывает все флаги в `/rgflags` и отключает списание через Vault |
| `regionblockacl.bypass` | `op` | Обход всех ограничений блоков, владения регионом, лимитов и стоимости флагов |
| `regionblockacl.admin` | `op` | Доступ к `/regionblockacl reload\|info` и полный административный доступ |

> **Совет:** При включённой опции `gui.check-worldguard-permissions: true` в `flags-gui.yml` (включено по умолчанию) игроки со стандартными правами WorldGuard (`worldguard.region.flag.flags.<flag>.*`, `.own.*` или `.owner.*`) также получают доступ к этим флагам в `/rgflags`.

---

## Настройка

Пример фрагмента из `plugins/RegionBlockACL/flags-gui.yml`:

```yaml
gui:
  size: 54
  border-material: ORANGE_STAINED_GLASS_PANE
  inner-material: GRAY_STAINED_GLASS_PANE
  reset-all-slot: 53
  check-worldguard-permissions: true
  charge-on-reset: false

flags:
  pvp:
    page: 1
    slot: 10
    kind: STATE
    icon: IRON_SWORD
    permission: regionblockacl.flag.pvp
    cost: 0.0

  weather-lock:
    page: 1
    slot: 40
    kind: WEATHER
    icon: LIGHTNING_ROD
    permission: regionblockacl.flag.weather-lock
    cost: 250.0

  greeting-title:
    page: 2
    slot: 10
    kind: TITLE
    icon: NAME_TAG
    permission: regionblockacl.flag.greeting-title
    cost: 500.0
```

Основные настройки плагина (`language`, `storage.type`, `worlds`, `limits`, `behavior`, `gui`, `integrations`) находятся в `plugins/RegionBlockACL/config.yml` и перезагружаются на лету командой `/regionblockacl reload`.

---

## API для разработчиков

Подключите `RegionBlockACL` как `compileOnly`-зависимость, чтобы проверять правила доступа и перехватывать их изменения:

```java
import com.kasper.regionblockacl.api.BlockRuleChangeEvent;
import com.kasper.regionblockacl.api.RegionBlockAclAPI;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.util.Optional;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class MyAddonListener implements Listener {

    public boolean canPlayerUseBlock(Player player, Block block) {
        RegionBlockAclAPI api = RegionBlockAclAPI.get();
        if (api == null) {
            return true;
        }
        Optional<BlockRule> rule = api.getRule(block);
        if (rule.isPresent()) {
            Boolean decision = api.evaluateAccess(player, block);
            return !Boolean.FALSE.equals(decision);
        }
        return true;
    }

    @EventHandler
    public void onRuleChange(BlockRuleChangeEvent event) {
        if (event.getAction() == BlockRuleChangeEvent.ChangeAction.REMOVE) {
            // Проверка или отмена изменения правила блока
            BlockRule previous = event.getPreviousRule();
        }
    }
}
```

---

## Вопросы и проблемы

[Создайте issue](https://github.com/Shamanalle/region-block-acl/issues/new/choose), указав версии Minecraft, серверной платформы, WorldGuard и RegionBlockACL, а при ошибке приложите `logs/latest.log`.

---

## Сборка из исходников

Требования: **Java 21** и Git. Подробнее о структуре модулей и правилах разработки см. [CONTRIBUTING.md](CONTRIBUTING.md#русский).

```bash
git clone https://github.com/Shamanalle/region-block-acl.git
cd region-block-acl
./gradlew clean :common:test :bukkit:shadowJar
```

Готовый JAR-файл плагина появится по пути:

```text
bukkit/build/libs/RegionBlockACL-1.1.1.jar
```

---

## Лицензия

Распространяется под лицензией [MIT](LICENSE). Copyright (c) 2026 Shamanalle.
