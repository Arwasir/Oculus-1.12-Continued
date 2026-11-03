# 33 — Iris parity matrix (Oculus 1.12.2)

Срез: **2026-11-03**. Порт: `I:\MINECRAFT_MODS\Oculus-1.12_`, commit `fd5900e5c`.
Референс: `I:\MINECRAFT_MODS\Iris`, HEAD `bff1e69cb` (2026-09-15), модуль `common`, 616 `.java`.
Порт без vendored JOML: 477 `.java` (548 с `vendored/joml`).

> **Главная оговорка.** Дерева Iris 1.16.5 больше нет. Референс — **современный** Iris
> (1.8+). Всё, что помечено `modern-only`, в baseline 1.16.5 не входило и не является
> долгом порта. Обратное неверно: если функция есть в modern и физически возможна в
> 1.12.2, она считается долгом, даже если в 1.16.5 её не было.

Статусы: `implemented`, `partially implemented`, `parsed only`, `compiled only`,
`unverified`, `verified <дата>`, `DEAD <что опровергнуто>`.
`not implemented` используется как отрицание, когда в словаре нет подходящего слова;
`N/A 1.12.2` — функция физически неприменима к платформе.

---

## A. Что реализовано и работает

| № | Подсистема | В референсе | Состояние порта | Доказательство / примечание |
|---|---|---|---|---|
| A1 | Загрузка паков: папка/zip, `shaderpacks/`, перезагрузка | `shaderpack/discovery`, `ShaderPack` | `implemented` | Паки Unbound/BSL/Sildur's/Photon грузятся; reload R проверялся |
| A2 | `#include`: граф, абсолютные пути, дубликаты | `shaderpack/include` (6) | `implemented` | `shaderpack/include` (5) |
| A3 | JCPP-препроцессор GLSL + properties | `shaderpack/preprocessor` | `implemented` | `preprocessor` (5) |
| A4 | Трансформация/патч GLSL: атрибуты, версии, uniforms | `pipeline/transform` (25) | `partially implemented` | Порт: 6 трансформеров вместо 14 в modern; ядро для 1.12.2 покрыто |
| A5 | Fallback-программы при отсутствии `gbuffers_*` | `pipeline/programs` | `implemented` | `ProgramFallbackResolver` |
| A6 | Набор программ: `shadow`, `shadowcomp`, `prepare`, `gbuffers_*`, `deferred`, `composite`, `final` + compute | `pipeline/programs` (15) | `implemented` | `ProgramSet`: 18 gbuffers-программ (включая water/hand_water/entities_translucent/entity_eyes) |
| A7 | Render targets: colortex0–15, legacy gcolor/gdepth/gnormal/composite/gaux1–4, форматы, clear, flip | `targets` (13) | `implemented` | `IrisLimits.MAX_COLOR_BUFFERS = 16`; `PackRenderTargetDirectives` |
| A8 | `size.buffer.<name>` (масштаб буфера, в т.ч. дробный) | `shaderpack/properties` | `implemented` | `ShaderProperties:152`; Photon использует |
| A9 | `depthtex0/1/2` + стратегии копирования (blit / `glCopyImageSubData`) | `targets`, `gl/texture` | `implemented` | `RenderTargets.copyPre*`, `DepthCopyStrategy`; см. дефект D14 |
| A10 | Shadow map, дисторсия, `shadowcolor`, `shadowcomp`, culling-режимы | `shadows` (16) | `implemented` | `ShadowRenderer`, `shadows/frustum` (8); дефекты D7–D10, D12 |
| A11 | Deferred / composite / final, ping-pong буферов | `pipeline` (52) | `implemented` | `CompositeRenderer`, `flipper` |
| A12 | PBR / LabPBR: normal+specular, атлас, мипмапы, форматы | `pbr` (28) | `implemented` | Порт: `texture/pbr` (12) + `format` (4) + `mipmap` (5) + `util` (3); `verified 2026-10-05` (PBRBIND) |
| A13 | Материал-карты: `block.properties`, `item.properties`, `entity.properties`, `layer.` | `shaderpack/materialmap` (8) | `implemented` | `IdMap`, `BlockMaterialMapping`, `LegacyIdMap` |
| A14 | Кастомные текстуры `texture.<stage>.<name>` | `shaderpack/texture` | `implemented` | `CustomTextureManager`; `noise.png` починен 2026-10-24 |
| A15 | Шум: `noise.png`, custom noise path | `pathways`/`custom` | `implemented` | `NoiseTexture`, `NativeImageBackedNoiseTexture` |
| A16 | Options GUI: экраны, профили, sliders, subscreens, `screen.*` | `gui` (30), `shaderpack/option` (27) | `implemented` | `shaderpack/option` (26), `gui` (30) |
| A17 | `shaders.properties`: `clouds`, `oldLighting`, `sun`, `moon`, `vignette`, `alphaTest.*`, `blend.*`, `shadow*`, `particlesBeforeDeferred`, flips | `shaderpack/properties` (9) | `implemented` | `ShaderProperties`, `PackDirectives` |
| A18 | Color space conversion | `pathways/colorspace` | `implemented` | `colorspace` (4) |
| A19 | Blend/alpha-test override, per-program и per-buffer | `gl/blending` (11) | `implemented` | `gl/blending` (12), `BufferBlendOverride` |
| A20 | Compute-шейдеры: `compute`, dispatch в shadow/composite/final | `pipeline/programs`, `gl/program` | `implemented` | `ComputeProgram`, `ComputeDirectiveParser`; **в рантайме не проверялось** (`compiled only`) |
| A21 | Патч vanilla/Sodium-программ, `PatchedShaderPrinter` | `pipeline/transform` | `implemented` | `SodiumTerrainTransformer`, `IrisChunkProgram*` |
| A22 | Iris API v0 | `apiimpl` (2) | `implemented` | `IrisApiV0Impl.isShaderPackInUse()` |
| A23 | Sodium/Relictium-совместимость (terrain, shadow-map, block_id) | `compat/sodium` (23) | `implemented` | Порт: `compat/sodium` (64); дыры чанков закрыты (подтверждено пользователем) |
| A24 | Встроенные uniform-ы (камера, небо, время, туман, id, матрицы) | `uniforms` (36) | `implemented` | `uniforms` (17); каталог — заметка [[40-Uniform-Catalog]] |
| A25 | `centerDepthSmooth` | `pathways/CenterDepthSampler` | `partially implemented` | Механизм есть, но семпл берётся **после** руки (`finalizeLevelRendering:1487`), у Iris — в `beginHand`; см. D14 |
| A26 | Hand: фаза `HAND_SOLID`, `gbuffers_hand`, `gbuffers_hand_water` | `pathways/HandRenderer` | `partially implemented` | Рука рисуется vanilla `ItemRenderer` в своей фазе; глубина сжимается `MC_HAND_DEPTH` (`compiled only` 2026-11-03); порядок «после прозрачных» отличается от Iris |
| A27 | `SEPARATE_HARDWARE_SAMPLERS` | `FeatureFlags` | `partially implemented` | Флаг заявлен `true`, но в 1.12.2 один namespace сэмплеров; фактическая поддержка не проверена |
| A28 | `PER_BUFFER_BLENDING`, `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT` | `FeatureFlags` | `implemented` | `FeatureFlags.java` |

---

## B. Чего нет или что неполно (главный список долгов)

| № | Функция | В референсе | Состояние порта | Влияние |
|---|---|---|---|---|
| B1 | **Custom uniforms**: `uniform.<type>.<name> = expr` (выражения, `smooth`, `if`, векторы, `between`, …) | `uniforms/custom` (14) + `uniforms/custom/cached` (12) + `parsing` (9) | `partially implemented` — только `HardcodedCustomUniforms` для Complementary/BSL/Sildur's/Reimagined; парсера нет (`ShaderProperties`: `TODO: Parse custom uniforms`) | **Главная причина поломки Photon.** У Photon **53** директивы `uniform.*`; все его `sun_dir`, `time_noon`, `me_fade`, `view_res`, `taa_offset` и т.д. остаются 0. Любой незнакомый пак с `uniform.*` тоже получит нули |
| B2 | **Custom images** `image.<name> = …` (`GlImage`, `ImageClearPass`) | `gl/image` (5) | `partially implemented` — есть `ImageBinding`/`ImageHolder`/`ImageLimits` и фиксированные `colorimgN`/`shadowcolorimgN`; директивы `image.*` не парсятся, `GlImage`/`ImageClearPass` отсутствуют | У Photon **18** строк `image.*` и `imageStore` в compute (`floodfill.glsl:112`, `voxelization.glsl:126`, `write_indirect.glsl:4`). Запись идёт в юнит 0 без привязанного изображения — мусор и риск `GL_INVALID_OPERATION` |
| B3 | **SSBO** `buffer.<name>`, `layout(std430)` | `gl/buffer` (4) | `not implemented` — 0 вхождений `SSBO`/`std430` в порте | Паки на SSBO не запустятся корректно. У Photon SSBO нет, но у других паков есть |
| B4 | **Render scale** (`renderScale`) | `shaderpack/properties` | `not implemented` — `renderScale` не встречается; есть только `scale.<program>`/`size.buffer` | Photon: `photonics.renderScale = TAAU_RENDER_SCALE`; без него TAAU-ветка работает в полном разрешении |
| B5 | **Entity render contexts** (per-entity контекст/программа, modern) | `mixin/entity_render_context` (24) | `not implemented` — в порте 2 класса: пустой `MixinBlockRenderManager` и `MixinRenderManager`, целящийся в 1.16 `PoseStack` (мёртв, не зарегистрирован) | Нет раздельного контекста для сущностей; `entityId`-карты парсятся, но modern-механизм контекста отсутствует |
| B6 | **Feature flags** | 14 флагов | `partially implemented` — 5: `SEPARATE_HARDWARE_SAMPLERS`, `PER_BUFFER_BLENDING`, `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT`, `UNKNOWN` | Нет `CUSTOM_IMAGES`, `REVERSED_CULLING`, `HIGHER_SHADOWCOLOR`, `BLOCK_EMISSION_ATTRIBUTE`, `CAN_DISABLE_WEATHER`, `SSBO`, `FADE_VARIABLE`, `TEXTURE_FILTERING`, `TESSELLATION_SHADERS`. **Неизвестный required-флаг = экран «пак не поддерживается»** (`FeatureFlags.isInvalid` → `true`) |
| B7 | **Tessellation shaders** | `FeatureFlags.TESSELLATION_SHADERS` | `not implemented` | Паки с tessellation не запустятся; в 1.12.2 GL это возможно, но не сделано |
| B8 | **Particle rendering settings** (`ParticleRenderingSettings`, modern) | `shaderpack/properties` | `partially implemented` — есть `particlesBeforeDeferred`, но нет отдельного объекта настроек | Частицы: известный дефект (полупрозрачны, видны только вблизи), причина не найдена |
| B9 | **Entity/lightning render layers** (`BufferSourceWrapper`, `RenderingWrapper`, `SetStateShard`, `LightningRenderStateShard`) | `layer` (10) | `partially implemented` — 7 классов: базовые shard-ы и `OuterWrappedRenderType` | Молнии/часть сущностных слоёв не получают контекст пака |
| B10 | **`CAN_DISABLE_WEATHER`** | `FeatureFlags` | `partially implemented` — фаза `Weather` есть, отключения погоды паком нет; флаг отсутствует | Паки, требующие отключение погоды, будут отвергнуты по B6 |
| B11 | **`HIGHER_SHADOWCOLOR`** | `FeatureFlags` | `unverified` — `ShadowRenderTargets` берёт форматы из `shadowDirectives`, но флаг отсутствует | Паки с повышенным форматом shadowcolor могут быть отвергнуты |
| B12 | **`IRIS_FEATURE_*` defines** | `IrisDefines` | `partially implemented` — только optional-флаги, которые прошли `FeatureFlags.isInvalid` | См. B6 |
| B13 | **Modern program-map abstraction** (`pipeline/programs` 15 классов) | `pipeline/programs` | `implemented` иначе — `ProgramSet`/`ProgramSource`/`ProgramFallbackResolver` | Не долг: архитектурная разница, функциональность покрыта |
| B14 | **Modern split трансформеров** (`Vanilla*`, `Sodium*`, `DH*`, `EntityPatcher`, `TextureTransformer`, `LayoutTransformer`) | `pipeline/transform` (25) | `partially implemented` — 6 трансформеров | Покрывает 1.12.2-пути; modern-фичи (DH, entity patcher) отсутствуют |

### Почему Photon v1.4 не может работать (гипотеза, `unverified`)

Не проверено в клиенте, но следует из кода пака и порта:

1. Photon объявляет **53** `uniform.*` и **18** `image.*` в `shaders.properties`.
2. Порт не парсит ни то, ни другое (B1, B2).
3. Photon содержит **10 compute-шейдеров** и пишет в изображения (`imageStore`).
4. `#requiredFeatures` у Photon нет — поэтому пак **не отвергается**, а молча получает нули
   и незаполненные изображения. Это объясняет «дублированные квадранты», «canny» и «ночь днём»
   лучше, чем дефект конкретного фильтра.

Kill-условие гипотезы: после реализации B1+B2 (или минимального парсера `uniform.*`/`image.*`)
Photon перестаёт показывать эти симптомы. До этого статус — `unverified`.

---

## C. Инфраструктура GL и платформенные отличия

| № | Вопрос | Состояние | Примечание |
|---|---|---|---|
| C1 | Нет `MatrixStack` — матрицы из GL | `implemented` | `GlStateManager.getFloat(GL_MODELVIEW/PROJECTION_MATRIX)` |
| C2 | Нет DSA — bind-then-operate | `implemented` | `IrisRenderSystem`/`DsaState`-обёртки; расхождение tracked/raw — известный класс багов |
| C3 | Глубина главного FBO — renderbuffer | `implemented` | Порт владеет depth-текстурой и сам её чистит |
| C4 | Texture units: атлас 0, lightmap 1 | `implemented` | modern использует 2 — не копировать |
| C5 | LWJGL 2 / GL compatibility, `ftransform`, fixed-function GLSL | `implemented` | `gbuffers_hand` пишет `gl_Position = ftransform()` (`:211`) |
| C6 | Отсутствующие константы LWJGL 2 | `implemented` | Литералы; спрашивать `mc-source` |
| C7 | Depth copy strategies | `implemented` | `glCopyImageSubData` при GL 4.3, иначе blit |
| C8 | `GL_MAX_DRAW_BUFFERS` / `MAX_TEXTURE_IMAGE_UNITS` | `implemented` | `SamplerLimits`, `ImageLimits` |

---

## D. Известные функциональные дефекты (13 пунктов пользователя)

| № | Дефект | Состояние 2026-11-03 | Что известно / следующий шаг |
|---|---|---|---|
| D1 | Под водой рука невидима | `unverified` | Сжатие глубины руки задеплоено (`compiled only`); проверить `eye=1` |
| D2 | В лаве нет эффекта глубины | `unverified` | Измерено: в пикселях руки `z0=0.9294` (после фикса ≈0.5537), `z1=0.9937` — фон. `composite.glsl:191-192` при `isEyeInWater==2 && z1==1.0` заменяет цвет на `fogColor*5` |
| D3 | Неверный эффект камеры | `unverified` | Диагностики в доках нет |
| D4 | Вода без глубины сбоку | `unverified` | Связан с D2/D14 |
| D5 | Объёмный свет сквозь листву | `unverified` | Не диагностировано |
| D6 | Предмет в руке: мир сквозь предмет + яркость при повороте | `compiled only` | `MixinEntityRenderer_HandDepth`: `S*P`, `S=diag(1,1,0.125)` после `gluPerspective`; ждёт перезапуска |
| D7 | BSL: тени сломаны/растянуты/едут за игроком | `unverified` | Гипотеза «неверный sunPosition» — `DEAD` (dot 0.9999998); матрицы теней проверялись |
| D8 | Sildur's: случайная затенённость блоков | `unverified` | — |
| D9 | Sildur's: лунный свет сквозь блоки | `unverified` | — |
| D10 | Sildur's: объёмный свет сломан | `unverified` | — |
| D11 | Wireframe вместо vanilla-обводки блока | `unverified` | — |
| D12 | Sildur's: тени мобов исчезают под углами | `unverified` | — |
| D13 | Photon: дублированные квадранты, canny, ночь днём | `unverified` | Гипотеза B1+B2; см. выше |
| D14 | `depthtex1` не содержит руку (в отличие от Iris) | `verified 2026-11-03` (измерение) | В 1.12.2 рука рисуется **после** прозрачных; Iris — до. Объёмный свет марширует по `depth1` и аддитивно ложится на руку |

### Прочие открытые дефекты (вне списка 13)

| Дефект | Состояние | Примечание |
|---|---|---|
| `[GLCHK]` 1282, ~1/кадр | `unverified` | 76 ошибок за сессию 19:05–19:15, теги `post-terrain-layer`/`post-entities`/`post-sky`; причина не найдена |
| Частицы полупрозрачны и видны только вблизи | `unverified` | `ParticleManager.renderParticles` сам включает blend/alphaFunc |
| Сундуки/block entities «плоские» | `unverified` | Гипотеза: `mc_midTexCoord` = 0 вне чанк-пайплайна |
| Мобы чёрные / pixelated glare | `unverified` | `[ENTTEX] trackedActive=0 rawActive=33984`; `entityId=-1` у части мобов |
| Облака: смешение vanilla/noise | `unverified` | Своего noise-cloud рендерера в порте нет |
| Аврора каждую ночь | `unverified` | Гипотеза: uniform-гейт (`inSnowy`, `moonPhase`) |
| Падающий песок | `unverified` | Зонд `[FALLING]` не сработал — проверить условие зонда |
| `centerDepthSmooth` семплится после руки | `verified` (код) | `finalizeLevelRendering:1487`; у Iris — `beginHand` |

---

## E. Неприменимо в 1.12.2 (`N/A 1.12.2`) / modern-only

| Функция | Почему N/A |
|---|---|
| Distant Horizons (`compat/dh` 11 классов, `dhDepthTex`, DH-трансформеры) | DH не существует для 1.12.2 |
| Fabulous graphics (`mixin/fabulous`) | В 1.12.2 нет fabulous-пайплайна |
| Entity culling (modern) | Нет соответствующего API |
| `TagEntry` материал-карт | Тегов предметов/блоков нет до 1.13 |
| `MojLambdas`, `NeoLambdas`, `platform`, `UpdateChecker` | Платформенные/лаунчерные различия |
| `IndirectPointer`, `FilledIndirectPointer` | Modern-механизм indirect dispatch |
| `ImageInformation`, `GlTexture`, `TextureDefinition`, `TextureWrapper` | Modern-рефактор текстур; порт использует свои обёртки |
| `IrisExtendedBufferBuilder`, `MemoryAccess`, `MojangBufferAccessor` | Modern-рефактор вершинных буферов |

---

## F. Сводка

- **Реализовано (A):** 28 направлений, из них ядро рендера, тени, PBR, материал-карты,
  options GUI, color space, blend/alpha, compute, Sodium — на месте.
- **Долги (B):** 10 функциональных пробелов. Критичные по влиянию на паки:
  1. **B1 custom uniforms** — ломает Photon и любой пак с `uniform.*`;
  2. **B2 custom images** — ломает Photon и паки с `image.*`;
  3. **B6 feature flags** — отвергает паки с required-флагами, которых нет в списке;
  4. **B3 SSBO** — паки на SSBO;
  5. **B4 renderScale** — TAAU/апскейл-ветки.
- **Дефекты (D):** 14 пунктов; закрыт только D6 (и то `compiled only`).
  D2/D4/D14 — один корень: `depthtex1` без руки + порядок «рука после прозрачных».
- **Приоритет следующего среза:** проверить D6 в клиенте; затем D2/D4/D14 (масочный
  патч `depthtex1`); затем B1+B2 (Photon); B6 — дешёвый фикс совместимости.

## Источники

- `I:\MINECRAFT_MODS\Iris\common\src\main\java\net\irisshaders\iris` — структура и классы.
- `I:\MINECRAFT_MODS\Oculus-1.12_\src\main\java\net\coderbot\iris` — структура порта.
- `docs/evidence-log.md`, `docs/agent-handoff.md` — статусы и измерения.
- `I:\MINECRAFT_MODS\Shaders_examples\photon_v1.4\shaders\shaders.properties` — 53 `uniform.*`,
  18 `image.*`, 10 compute.
- `ComplementaryUnbound_r5.2.2` — `gbuffers_hand.glsl:100,211`, `volumetricLight.glsl:120`,
  `composite.glsl:191-192`.

#ref #parity
