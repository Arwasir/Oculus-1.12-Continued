# План 2026-12-15 — паритет с modern Iris/Oculus и интерфейс шейдеров

Статус-слова: `implemented` · `partially implemented` · `parsed only` · `compiled only` ·
`unverified` · `verified <дата>` · `DEAD <что опровергнуто>`.
Справочник по пакам: `docs/shader-pack-interactions.md`. Карточки: `docs/kanban.md`.

## 1. Чего не хватает до modern Iris/Oculus

Проверено по `Shaders_examples` (скан `docs/tmp_feature_scan.txt`, 2026-12-14) и коду порта.
Порядок — по влиянию на запуск и картинку.

### P0 — паки не запускаются / не грузятся программы

| № | Что | Паки | В modern | В порте сейчас | Зависимость |
| --- | --- | --- | --- | --- | --- |
| M-01 | `FeatureFlags` неполный | Noble, RenderPearl, Reverie, Shrimple (required) | 13 флагов, `isInvalid` case-insensitive, alias `TESSELATION_SHADERS` | 5 флагов, регистрозависим, алиаса нет | см. M-02…M-06 |
| M-02 | `CUSTOM_IMAGES`: `image.*` | Bliss, BSL v10, Comp. ×2, Mellow, photon, RenderPearl, Reverie, Shrimple, Solas (10 паков) | `ShaderProperties` (`image.`), `GlImage`, `ImageClearPass`, `ProgramImages` | парсера нет; `IrisImages`/`ProgramImages` есть | B-04, B-10 |
| M-03 | `SSBO`: `bufferObject.*` + `layout(std430)` | Noble, RenderPearl, Reverie, Shrimple (4) | `ShaderStorageBufferHolder`, `ShaderStorageInfo` | ничего | B-07 |
| M-04 | `HIGHER_SHADOWCOLOR` | Reverie (required) | 8 shadowcolor (`MAX_SHADOW_COLOR_BUFFERS_IRIS=8`) | 2 (`MAX_SHADOW_COLOR_BUFFERS=2`) | — |
| M-05 | `BLOCK_EMISSION_ATTRIBUTE` (`at_midBlock.w`) | RenderPearl (required); Bliss, Mellow, Reverie (optional) | `lightValue` в 4-й байт вершины | `MID_BLOCK` 3 BYTE, `.w` не пишется | B-11 |
| M-06 | `TESSELATION_SHADERS` (`.tcs/.tes`) | Shrimple (optional; файлы есть) | `supportsTesselation` | `.gsh` читается, `.tcs/.tes` нет | — |
| M-07 | `gbuffers_block_translucent` | Bliss, Noble, photon, RenderPearl, Reverie, Shrimple | `ProgramId.BlockTrans` | ProgramId и ProgramSet не знают программу | — |
| M-08 | `begin` (composite-стадия начала кадра) | Mellow, Reverie (`begin.csh`) | `ProgramArrayId.Begin`, `CompositePass.BEGIN`, `beginRenderer` до shadow | нет | — |
| M-09 | Баг `ProgramSet:112` | любой пак с `deferred.length > composite.length` | — | цикл по `deferred.length` для массива `composite.length` | — |

### P1 — паки запускаются, но картинка/логика неверна

| № | Что | Паки | В modern | В порте |
| --- | --- | --- | --- | --- |
| M-10 | `mc_chunkFade` (`FADE_VARIABLE`) | BSL v10, RenderPearl, Reverie | `const float = -1.0` (vanilla) / расчёт по section fade (sodium) | переменной нет |
| M-11 | `particles.ordering` (`BEFORE/MIXED/AFTER`) | 9 паков (BSL, Comp ×2, Mellow, Noble, RenderPearl, Reverie, Shrimple, Solas, superDuperVanilla) | `ParticleRenderingSettings`, фазы OPAQUE/TRANSLUCENT | директива не парсится; `PhasedParticleManager` мёртв |
| M-12 | `cloudTime` | Shrimple | `PER_TICK` uniform | uniform-а нет |
| M-13 | dispatch `shadowcomp.csh` | Complementary (VERYHIGH+), photon, Bliss | `ShadowCompositeRenderer` | метод `getShadowCompCompute()` без вызова | B-03 |
| M-14 | custom uniforms: неизвестные имена | Complementary | резолвер знает имена | `Unknown variable: BIOME_*` (R-04) |
| M-15 | Сырые текстуры `TEXTURE_1D/2D/3D .bin` | Mellow, Sundial, photon | raw definition + upload | нет | B-05 |
| M-16 | Индексы атрибутов `mc_Entity` и др. | Sundial (`layout(location=10/11)`) | engine binds, пак не хардкодит | A-01 не закрыт для чанк-пути | A-01 |
| M-17 | fallback `mc_Entity.x` = `Block.getIdFromBlock` | все, кто читает `mc_Entity` | OptiFine/Iris fallback | `-1` для неописанных блоков | A-02 |
| M-18 | Entity render context (`entityId`, `blockEntityId`, `heldItemId`, `itemId`) | Comp., Shrimple, Solas, Sildur's и др. | per-entity контекст | `partially implemented` | B-05 старой матрицы |

### P2 — прочее modern (в текущем наборе паков не требуется или опционально)

- `renderScale`, `CAN_DISABLE_WEATHER`, `TEXTURE_FILTERING` — в паках не объявлены.
- `gbuffers_particles*` (photon — есть `gbuffers_particles`) — ProgramId нет (B-06).
- 16-bit storage / subgroup extensions (Noble, photon) — B-08.
- Производительность: TEMPORARY readback-пробы идут в обычном режиме (T2 плана 2026-11-25).

## 2. Интерфейс шейдеров (в работе)

| № | Проблема | Ожидание | Статус |
| --- | --- | --- | --- |
| UI-01 | Порядок значений опций перемешан (`low-ultra-high-medium`) | порядок как объявил пак (`[LOW MEDIUM HIGH ULTRA]`) | в работе (воркер `oculus-porter-gui`) |
| UI-02 | Меню шейдеров с фоном-землёй, а не прозрачное как в Sodium/modern | полупрозрачный фон поверх мира, списки без своей подложки, тёмные полупрозрачные панели | в работе (воркер `oculus-porter-gui`) |
| UI-03 | Проверить согласованность экранов настроек шейдеров и видео-настроек | как в Oculus 1.20 / Iris | после UI-01/UI-02 |

## 3. Баги, о которых сообщил пользователь (2026-12-15)

Карта `симптом → подсистема` — `docs/analysis-2026-12-15-reported-shader-defects.md`
(воркер `oculus-porter-research`). Сводка по пакам:

- **Aurora 5.6**: накопление неба (flip/clear буфера), «верхний слой земли» с зазорами до пещер
  (атрибуты `mc_Entity`/`at_midBlock`/волна), проверить все настройки.
- **Sildur's Vibrant Extreme**: случайное затемнение блоков (C-03), глубина воды при взгляде
  сбоку, эффект воды.
- **Complementary Unbound**: лава без depth-эффекта (C-04), god rays.
- **Complementary Reimagined**: не работает на medium+ (shadowcomp compute / опции).
- **Mellow**: тени верны только с одной стороны света.
- **Shrimple, Noble, RenderPearl** (и др.): не запускаются — FeatureFlags (M-01…M-06).
- **Sundial Lite**: полосатое небо, тени-полосы, швы блоков, невидимое цветное стекло,
  вода без шейдеров, нет предмета в руке, чёрное небо, бесконечные тени, градиент по граням,
  экран красится стеклом (A-01 + B-05 + глубина/рука).
- **photon**: «окошки» слоёв, вечная ночь.
- **§lE-LITE**: наслоение стекла, чёрный взрыв фейерверка, неявное солнце/дымка.
- **Pastel**: атлас предметов (лаймовое стекло поверх алмазных штанов), красная плоскость
  вместо солнца.
- **Solas**: bloom под углом поверх неба.
- **Все паки**: глубина воды при взгляде сбоку (вне воды).

## 4. Порядок работ

1. **Волна 1 (запущена 2026-12-15)**: UI-01/UI-02 (`oculus-porter-gui`), M-10+M-12
   (`oculus-porter-uniforms`), M-07/M-08/M-09 (`oculus-porter-programs`), M-11
   (`oculus-porter-particles`), карта дефектов (`oculus-porter-research`).
2. **Волна 2**: M-02 `image.*` + M-01 флаги `CUSTOM_IMAGES`; M-03 SSBO + флаг; M-04
   `HIGHER_SHADOWCOLOR`; M-05 `at_midBlock.w` + флаг; M-01 нормализация `FeatureFlags`
   (`REVERSED_CULLING`, `FADE_VARIABLE` после M-10).
3. **Волна 3**: M-13 dispatch `shadowcomp.csh`; M-08 проводка `begin`; M-11 проводка фаз
   частиц; A-01/A-02.
4. **Волна 4**: дефекты из §3 по приоритету research-документа (Sundial, Sildur's, Comp, Aurora,
   Pastel, Solas, photon, E-LITE, Mellow, вода со стороны).
5. Сборка/деплой — один срез за раз, после каждого `clean compileJava reobfJar` и прогона в
   клиенте `log-probe`; записи в `docs/evidence-log.md` и `docs/agent-handoff.md`.

## 5. Ссылки

- `docs/shader-pack-interactions.md` — справочник взаимодействий по пакам.
- `docs/analysis-2026-12-15-reported-shader-defects.md` — разбор симптомов (когда появится).
- `docs/kanban.md` — карточки A-01, A-02, B-01…B-11, R-02, R-04, C-03, C-04, P-01, P-03.
- Современный Iris: `I:\MINECRAFT_MODS\Iris\common\src\main\java\net\irisshaders\iris`.
- Современный Oculus: `I:\MINECRAFT_MODS\Oculus\src\main\java\net\irisshaders\iris`.
