# План: shadow block entities и debug-пробы (handoff следующему ИИ)

Дата: 2026-11-25. Статус: **план; код не начат**. Основание — прогон 22:50–22:55
(ComplementaryUnbound_r5.2.2, shaders on), Nsight API-таблица и чтение кода порта.
Референсы: `I:\MINECRAFT_MODS\Oculus` (1.20.1), `I:\MINECRAFT_MODS\Iris`,
`I:\MINECRAFT_MODS\Shaders_examples\ComplementaryUnbound_r5.2.2`.
Relictium: `I:\MINECRAFT_MODS\Relictium` (не менять в рамках этого плана).

Целевой путь в проекте Oculus:
`I:\MINECRAFT_MODS\Oculus-1.12_\docs\plan-2026-11-25-shadow-blockentities-debug-probes.md`.

Статус-слова: `implemented` · `partially implemented` · `parsed only` · `compiled only` ·
`unverified` · `verified <дата>` · `DEAD <что опровергнуто>`.

---

## 0. С чего начать следующему ИИ

1. Прочитать этот файл, затем `docs/agent-handoff.md` (верхняя запись), `docs/kanban.md`,
   `docs/plan-2026-11-16-shadow-and-chunk-attributes.md` (стиль и уже принятые решения).
2. Не трогать Relictium: шов — публичный API (см. §5).
3. Начать с T1 (shadow block entities) и T2 (debug-пробы): оба локальны для Oculus,
   измеримы, не требуют изменения Relictium.
4. Каждый срез: `clean compileJava`, `reobfJar`, деплой **только**
   `oculus-mc1.12.2-0.1.jar` (`-all.jar` — никогда), бэкап `<jar>.bak-yyyyMMdd-HHmm`,
   затем один прогон и `docs/evidence-log.md`/`docs/agent-handoff.md`.

---

## 1. Что уже известно (verified по логу и Nsight, 2026-11-25)

Сцена: тестовая камера со стеклом/витражом, ComplementaryUnbound_r5.2.2, shaders on,
`enableShaders=true`, `debugTerrainView=off`, `enableDebugOptions=false`.

| Наблюдение | Значение |
| --- | --- |
| `[SHADOW] pass done` | `be=6` каждые 5 с (6 block entities в shadow pass) |
| `[QUEUE]` | при движении `max_sort=44`, `max_rebuild=4309`; в покое 0 |
| `[TERRAIN FEED]` | `pass=TRANSLUCENT override=IrisChunkProgram vertexType=XHFPModelVertexType extended=true gbufferDet=0.99999994` |
| `[FRAME]` (22:54:20) | `avg=12.55 ms`; `render=1.81`, `draw setup=1.15`, `present=0.77`, `other=8.59`; solid/cutout/mipped/translucent = 0.67/0.31/0.47/0.36 |
| Nsight, shaders on | `Draws: 1381`, `Multi Draws: 209`, `Sub Draws: 11645`, `glMultiDrawArraysIndirect` **0.41 ms** |
| Nsight, shaders off (fixed-function) | `Draws: 83`, `Multi Draws: 211`, `Sub Draws: 11595`, 0.39 ms |
| `[FRAME] build` при `n=0` | `directPool` 56 460 buf / 926.45 MiB → 63 440 buf / 1007.99 MiB за 15 с; `direct=+0.00 MiB` |

Последние две строки — ключ: direct-буферы растут, когда **Relictium ничего не собирает**
(`n=0`, `direct=+0.00`). Значит, их выделяет Oculus (debug-пробы/readback), а не чанк-путь.

Террейн при этом не виноват: `glMultiDrawArraysIndirect` — 209 вызовов / 11 645 команд /
**0.41 ms GPU** (как и без Oculus: 211 / 11 595 / 0.39).

### 1.1. DEAD

- `DEAD: translucency sorting выключена с шейдерами`. `[QUEUE] max_sort=44` — CPU-сортировка
  Relictium работает; `[TERRAIN FEED]` показывает `gbuffers_water`/XHFP.
- `DEAD: 1 373 glDrawArrays — это Nsight-подсветка` **пока не доказано обратное**: паттерн
  (`count=4`, client arrays) совпадает и с подсветкой Nsight, и с per-quad рендером
  блочных сущностей. Пользователь настаивает, что таблица — 100% Minecraft; проверить
  переключателем подсветки в Nsight (T0).
- `DEAD: 17.91 ms update = подготовка задач`: в прогоне 21:43 это была GC-пауза 12.9 ms,
  совпавшая по секунде.

---

## 2. Находки по коду (parsed only, в клиенте не проверялись)

### 2.1. `shadowBlockEntities` парсится, но не применяется — T1

- `PackShadowDirectives` (строки 91–95) читает директивы:
  `shouldRenderEntities = ...orElse(true)`, `shouldRenderPlayer = ...orElse(false)`,
  `shouldRenderBlockEntities = ...orElse(true)`.
- `ShadowRenderer` (строки 96–98, 137–139) **уже хранит** эти флаги:
  `shouldRenderEntities`, `shouldRenderPlayer`, `shouldRenderBlockEntities`.
- `ShadowRenderer.renderBlockEntities` (строки 1204–1232) **не проверяет**
  `shouldRenderBlockEntities`: цикл по `visibleBlockEntities` и `TileEntityRendererDispatcher`
  выполняется всегда. Вызов — `renderShadows`, строка 1418.
- `ShadowRenderer.renderEntities` (строка 1126) — проверить, применяются ли
  `shouldRenderEntities`/`shouldRenderPlayer` к обычным сущностям и игроку.
- Пак Complementary в `shaders/shaders.properties` ставит `shadowBlockEntities=false`
  в профилях с `ENTITY_SHADOWS_DEFINE=-1`; лог всё равно даёт `[SHADOW] be=6`, а Nsight —
  1 349 draw с `count=4` (похоже на 6 сущностей × ~225 квадов). Это самый вероятный
  источник лишних draw.

**Как править:** не перечитывать пак и не добавлять новое поле; использовать готовые
`this.shouldRenderBlockEntities/…` — выйти из `renderBlockEntities` в начале или не
вызывать его в `renderShadows:1418`. Для сущностей — аналогично проверить
`renderEntities:1126` и `shouldRenderPlayer`. Сверить семантику `OptionalBoolean`
с modern Iris/Oculus: `DEFAULT` → `orElse(...)` уже заложен в `PackShadowDirectives`;
`shadowPlayer` по умолчанию `false`.

**Acceptance:** при паке с `shadowBlockEntities=false` — `[SHADOW] be=0`, число
`glDrawArrays count=4` падает примерно на 1 349, `[FRAME] other` уменьшается; при
`shadowBlockEntities=true` блок-сущности снова дают тени. Террейн (209 multi-draw /
0.41 ms) не меняется.

### 2.2. Debug-пробы и readback — T2

- `DeferredWorldRenderingPipeline.debugReadbackAt` (строки 1176–1210) делает
  `glReadPixels` и создаёт/удаляет FBO; вызовы — 1051, 1650, 1652, 1798, 1863, 1865,
  1868, 1903, 1905, 1907, 2120, 2122, 2124. Гейт только `%600` кадров.
- `debugReadbackHorizonStrip` (строка 1218+) читает полосу framebuffer'а.
- `ShadowRenderer`: `iris$dumpShadowMapPng` (586+), `shadowMapProbe` (633+), дамп на 722.
- Логи `[HAND]`, `[DEPTH]`, `[SHADOWMAT]`, `[ENTPROBE]`, `[TERRAIN FEED]`, `[READBACK]`
  идут каждые 5 с независимо от `enableDebugOptions=false`.
- Симптом: directPool 926→1008 MiB при `n=0` сборок Relictium; `other=8.59 ms` в кадре,
  тогда как чанк-проходы ~1.8 ms. Это не GPU-террейн.

**Как править:** ввести один флаг (`IrisConfig.enableDebugOptions` уже есть в
`oculus.properties`, либо системное свойство), под ним — все `debugReadback*`,
`shadowMapProbe`, `iris$dumpShadowMapPng`, `[HAND]`/`[DEPTH]`/`[SHADOWMAT]`/`[ENTPROBE]`.
Убедиться, что direct-буферы/FBO освобождаются; не оставлять пробу без пометки TEMPORARY
и записи в cleanup list. Для обычной игры флаг выключен; для диагностики — включается.

**Acceptance:** в покое `directPool` стабилен (без роста на десятки MiB/5 с), `other`
падает, в логе нет `[READBACK]`/`[HAND]`/`[DEPTH]` при выключенном флаге; чанк-путь не
изменяется.

### 2.3. Material ID для стекла/витража — T3

- Пак `shaders/block.properties`: `block.32000=water flowing_water`;
  `block.31000=stained_glass white_stained_glass`;
  `block.31001=stained_glass_pane white_stained_glass_pane`; цветные 31002–31031;
  `block.30008=tinted_glass`. **Простого `glass` в списке нет.**
- `gbuffers_water.glsl:195` — ветка `mat == 32000` только для воды;
  `shadow.glsl:157` — ветка `mat < 32020` для стекла/панелей/beacon.
- `BlockContextHolder.set` (строки 35–38) берёт `blockStateIds.getOrDefault(state, -1)`.
  Карта строится из `block.properties` (`BlockRenderingSettings`/`LegacyIdMap`);
  `LegacyIdMap` покрывает legacy 95/160 (`stained_glass`/`stained_glass_pane`).
- `[MATID]` в логе логирует **только воду** по условию в
  `MixinChunkBuildBuffers` (72–82); это не доказывает, что стекло без ID.

**Как проверить:** одноразовый TEMPORARY-лог для `Blocks.GLASS`,
`Blocks.STAINED_GLASS`, `Blocks.STAINED_GLASS_PANE` в `iris$setMaterialId`
(или печать `blockStateIds` для этих state). Ожидаемо: витраж 31000+, вода 32000.
Если простой `glass` даёт `-1`, решить: добавить маппинг (например, на 30008/31000)
или оставить `-1` и проверить, какую ветку пак выбирает для `mat < 0`.
Проверить на управляемом стенде: витражные панели, шейдеры on, тот же ракурс.

### 2.4. Translucency и XHFP — T4

- `IrisTerrainPass.GBUFFER_TRANSLUCENT("gbuffers_water")`; `IrisChunkProgramOverrides`
  (47–130) выбирает vertex/geometry/fragment для прохода; `[TERRAIN FEED]` подтверждает
  `IrisChunkProgram`/XHFP.
- Relictium сортирует **посекционно**; `ChunkBufferSorter` работает с активным
  `getVertexType()`. Если порядок неверен только на границах секций — это ограничение
  per-section сортировки, а не «шейдеры выключили сортировку».
- Первый фиолетово-красный кадр — Nsight frame debugger (`Frame Debugger: Active`),
  не финальный рендер; `debugTerrainView=off` в `oculus.properties`.
- Третий скриншот — окно Minecraft с сообщением «Shaders disabled!»; в этот момент пак
  был выключен, большие стеклянные боксы — тестовая камера. Нужен кадр с **включённым**
  Complementary на том же стенде.

### 2.5. Shadow map и distorted projection (справочно)

`shadow.glsl:301` `distortFactor = lVertexPos * shadowMapBias + (1.0 - shadowMapBias)` —
изогнутые чёрно-белые буферы в Nsight это shadow map с distortion пака, не баг.
`shadowtex0/1` (depth) и `shadowcolor0..N` создаются `ShadowRenderTargets`.

---

## 3. Задачи

| ID | Задача | Приоритет | Файлы |
| --- | --- | --- | --- |
| T1 | Применить `shouldRenderBlockEntities`/`shouldRenderEntities`/`shouldRenderPlayer` | P0 | `ShadowRenderer.java:96-98,137-139,1126,1204-1232,1412,1418` |
| T2 | Оградить debug-пробы/readback одним флагом; убрать рост direct-пула | P0 | `DeferredWorldRenderingPipeline.java:1176-1210,1218+`; `ShadowRenderer.java:586,633,722` |
| T3 | Проверить material ID стекла/витража; одноразовый лог | P1 | `MixinChunkBuildBuffers.java:72-82`; `BlockContextHolder.java`; `BlockRenderingSettings`/`LegacyIdMap` |
| T4 | Проверить порядок translucent-буфера с `gbuffers_water`; отделить per-section | P1 | `IrisChunkProgramOverrides.java:47-130`; Relictium `ChunkRenderTranslucencySortTask`/`ChunkBufferSorter` |
| T5 | Photon: собрать лог compile/link, зафиксировать partial/unsupported | P2 | `Shaders_examples\photon_v1.4` |

Статусы после реализации: `unverified` до клиентского прогона; после — `verified <дата>`
с номером бэкапа и логом.

---

## 4. Проверка (обязательная для каждого среза)

1. Один и тот же ракурс/сцена, F3 закрыт, окно 60 с.
2. Режимы: shaders off (fixed-function) и on; профили пака с
   `shadowBlockEntities=true/false`; Complementary, BSL, Photon (если грузится).
3. Собрать: `[FRAME] frames`, `[FRAME] build` (directPool/heap), `[QUEUE]`
   (max rebuild/sort), `[SHADOW]` (be), `[DRAW COUNT]`, `[HITCH]`.
4. Nsight: API summary при **выключенной** подсветке frame debugger; отдельно
   проверить, остаются ли `glDrawArrays count=4` (T0). Террейн-инвариант:
   ~209 multi-draw / ~11.6k команд / ~0.41 ms.
5. Ожидание T1: `[SHADOW] be=0` при `false`; `glDrawArrays` падает ~на 1 349;
   `other` падает; multi-draw не меняется.
6. Ожидание T2: `directPool` стабилен в покое; `[READBACK]`/`[HAND]`/`[DEPTH]` молчат
   при выключенном флаге.
7. Ожидание T3: витражные state дают 31000+; вода 32000; простой `glass` — осознанное
   решение, не случайный `-1`.

---

## 5. Шов Relictium — не ломать

- `ChunkRenderShaderBackend` делегирует `createShaders`/`begin`/`end`/`delete`/
  `getVertexType` активному `IShaderPipeline`; Oculus реализует его в
  `DeferredWorldRenderingPipeline`.
- Не менять арность/имя `begin(BlockRenderPass)`, `setupDrawBatches`,
  `addIndirectDrawCall(IIII)`, `createRegionTessellation`.
- Атрибуты 0–9, `u_TextureScale`, XHFP stride 44, позиции/смещения — контракт с
  патченными шейдерами.
- Поля shadow-list swap и `MixinChunkRenderManager` (`ObjectArrayFIFOQueue`,
  `updateChunks` HEAD cancel, `addChunk` `canRebuild` redirect) — не менять.
- `MixinChunkRenderRebuildTask` (`setRenderOffset`, `renderModel`, `FluidRenderer.render`,
  `hasTileEntity`) — `require=1`, вызовы не удалять.
- `MixinBlockRenderer` — HEAD/renderQuad `ColorABGR.mul` redirect.
- В render package Relictium — **ноль** `bindTexture`; атлас unit 0, lightmap unit 1.

---

## 6. Подсказки и ловушки

- Не «оптимизировать» 1 349 draw, пока не подтверждено, что это не подсветка Nsight:
  включить/выключить frame debugger highlight и сравнить таблицу. Если это блок-сущности,
  T1 уберёт их; если подсветка — таблицу нельзя использовать для перф-выводов.
- `[SHADOW] be` — это счётчик `ShadowRenderer.visibleBlockEntities`; он не доказывает,
  что draw попали в кадр, но `shouldRenderBlockEntities` уже есть — начать с него.
- `directPool` в `[FRAME] build` — это **все** direct-буферы JVM (BufferPoolMXBean);
  `direct=+…` — только Relictium. Рост при `n=0` = Oculus.
- `debugReadbackAt` гейтится `%600`, но `[HAND]`/`[DEPTH]`/`[SHADOWMAT]`/`[ENTPROBE]`
  могут выполняться чаще; инвентаризировать все `glReadPixels`/`createDirectByteBuffer`.
- Material ID: не выводить по шаблону; смотреть `BlockRenderingSettings`,
  `LegacyIdMap`, `BlockContextHolder`; `[MATID]` сейчас water-only по условию.
- Photon: не заявлять поддержку без лога; современные фичи (compute/custom images)
  могут быть `partially implemented`/`unsupported`.
- Изменения только в Oculus; Relictium не трогать. Если без изменения Relictium не
  обойтись — отдельный план и согласование шва.

---

## 7. Открытые вопросы

1. `OptionalBoolean.DEFAULT` для `shadowBlockEntities`/`shadowEntities` — какая
   семантика в modern Iris (true/false/наследование)? Сверить с `I:\MINECRAFT_MODS\Iris`.
2. Почему `[SHADOW] be=6` при `shadowBlockEntities=false`: поле не проверяется
   (гипотеза T1) или пак/профиль не применился? Проверить `PackShadowDirectives` в
   отладке (лог `shouldRenderBlockEntities`).
3. 1 349 `count=4` — блок-сущности или Nsight highlight? T0.
4. Простой `glass` без записи в `block.properties` — намеренно `-1` или нужен маппинг?
5. Photon: какие программы не компилируются/не поддерживаются в 1.12-порте.
