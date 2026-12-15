# Взаимодействия шейдерпаков с Iris/Oculus — сводный справочник

Дата среза: 2026-12-14. Источник данных о паках: `I:\MINECRAFT_MODS\Shaders_examples`
(распакованные паки; архивы `patched_shaders` не открываются). Порядок регенерации:
`docs/tmp_feature_scan.ps1` → `docs/tmp_feature_scan.txt` (директивы, фичи, программы,
атрибуты) и `docs/tmp_shader_audit.ps1` → `docs/tmp_shader_audit.txt` (токены GLSL, форматы).

Референсы: современный Iris `I:\MINECRAFT_MODS\Iris\common\src\main\java\net\irisshaders\iris`
и современный Oculus `I:\MINECRAFT_MODS\Oculus\src\...`. Состояние порта:
`I:\MINECRAFT_MODS\Oculus-1.12_\src\main\java\net\coderbot\iris`.

Статус-слова: `implemented` · `partially implemented` · `parsed only` · `compiled only` ·
`unverified` · `verified <дата>` · `DEAD <что опровергнуто>`.
«в клиенте» — последний известный результат прогона; пусто → `unverified`.

---

## 1. Таблица контрактов: что пак читает у Iris и что умеет порт

| Взаимодействие | Референс (Iris/Oculus) | Состояние порта | Карточка |
| --- | --- | --- | --- |
| `#version` compatibility profile | паки пишут `compatibility`, `ftransform`, fixed-function | `implemented` (порт остаётся на compat) | — |
| `uniform.*` / `variable.*` (custom uniforms) | `ShaderProperties` парсит выражения, `CustomUniforms` + `custom/cached` | `implemented` (код есть, ветки в chunk/composite/final), в клиенте `unverified`; ошибки `Unknown variable: BIOME_*` — R-04 | R-04 |
| `image.<name>` (custom images) | `ShaderProperties` (`image.`), `GlImage`, `ImageClearPass`, `ProgramImages`; флаг `CUSTOM_IMAGES` | `parsed only` → точнее: **парсера нет**, `IrisImages`/`ProgramImages` есть, директивы не читаются | B-04, B-10 |
| `bufferObject.<n>` / SSBO `layout(std430)` | `ShaderProperties` (`bufferObject.`), `ShaderStorageBufferHolder`, флаг `SSBO` | **нет**: ни парсера, ни буферов | B-07 |
| `texture.<stage>.<name>` / `customTexture.*` | PNG и raw-определения | PNG — `implemented`; raw `TEXTURE_1D/2D/3D .bin` — нет | B-05 |
| `iris.features.required/optional` | 13 флагов + `UNKNOWN`; неизвестный required = экран «пак не поддерживается»; optional → `IRIS_FEATURE_<FLAG>` define | 5 флагов (`SEPARATE_HARDWARE_SAMPLERS`, `PER_BUFFER_BLENDING`, `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT`, `UNKNOWN`); `isInvalid` регистрозависим, нет алиаса `TESSELATION_SHADERS` | B-09 |
| `gbuffers_block_translucent` | `ProgramId.BlockTrans`, часть `ENTITY_TRANSLUCENT` | **нет** ProgramId и маршрута | B-06 |
| `gbuffers_entities_translucent`, `gbuffers_entities_glowing`, `gbuffers_spidereyes`, `gbuffers_armor_glint`, `gbuffers_hand_water`, `gbuffers_line`, `gbuffers_clouds`, `gbuffers_beaconbeam`, `gbuffers_weather`, `gbuffers_damagedblock` | `ProgramSet` / `ProgramId` | `implemented` (все читаются в `ProgramSet`) | — |
| `gbuffers_particles*` | modern ProgramId | `parsed only`/нет | B-06 |
| `begin` (composite-pass в начале кадра) | `ProgramArrayId.Begin` → `CompositePass.BEGIN`, `beginRenderer` до shadow | **нет** (только `prepare`) | новый |
| `prepare`, `shadowcomp`, `deferred`, `composite`, `final` | массивы программ + compute | `implemented`; dispatch `shadowcomp.csh` — нет | B-03 |
| `particles.before.deferred` | флаг → `ParticleRenderingSettings.BEFORE` | `implemented` (parse + ветка) | — |
| `particles.ordering` | `ParticleRenderingSettings` (UNSET/BEFORE/MIXED/AFTER), фазы `OPAQUE`/`TRANSLUCENT` | **не парсится**; `PhasedParticleManager.setParticleRenderingPhase` есть, вызовов нет | новый |
| `program.<id>.enabled` | выражения условий | `implemented` (включая `&&`/`!`) | — |
| `size.buffer.*`, `scale.*`, `alphaTest.*`, `blend.*` (вкл. per-buffer) | `ShaderProperties` | `implemented` | — |
| `shadowTerrain/Entities/Player/BlockEntities`, `shadow.culling`, `shadowMapResolution`, `shadowDistance` | `PackShadowDirectives` | `implemented`; `shadow.culling=reversed` — R-02 (в клиенте `verified 2026-11-16` по `[SHADOWCULL]` для BSL/Complementary) | R-02 |
| Атрибуты `mc_Entity`, `mc_midTexCoord`, `at_tangent`, `at_midBlock`, `mc_chunkFade` | `SodiumTransformer`/`VanillaTransformer`; `XHFPModelVertexType` (stride 44 в порте) | `mc_Entity`/`mc_midTexCoord`/`at_tangent`/`at_midBlock` — расширенный формат + миксины есть (R-10 в Relictium), индексы A-01 спорны; **`mc_chunkFade` отсутствует** | R-10, A-01, A-02 |
| `at_midBlock.w` = emission (`BLOCK_EMISSION_ATTRIBUTE`) | `XHFPTerrainVertex` пишет `lightValue` в последний байт | элемент `MID_BLOCK` — 3 BYTE, `.w` не пишется | B-11 |
| `cloudTime` uniform | `IrisExclusiveUniforms` (`PER_TICK`, `CapturedRenderingState.cloudTime`) | **нет** | новый |
| `depthtex0/1/2`, `shadowcolor0/1`, legacy `gcolor/gdepth/gnormal/gaux*/composite` | `RenderTargets` | `implemented` (legacy-имена, форматы) | — |
| `HIGHER_SHADOWCOLOR` (8 shadowcolor против 2 у OptiFine) | `MAX_SHADOW_COLOR_BUFFERS_IRIS = 8` | порт: 2 буфера, флага нет | B-09 |
| `REVERSED_CULLING` (флаг) | флаг над `shadow.culling=reversed` | фича реализована (R-02), флаг не объявлен | B-09 |
| `FADE_VARIABLE` (флаг) | `mc_chunkFade` | после объявления `mc_chunkFade` — можно объявлять | B-09 |
| `TESSELATION_SHADERS` | `supportsTesselation`; `.tcs/.tes` | `.gsh` читается; `.tcs/.tes` нет | B-09 |
| `SEPARATE_HARDWARE_SAMPLERS` | отдельные namespace сэмплеров и image-юнитов | флаг объявлен `true`, фактическая поддержка не проверена | B-09 |
| `PER_BUFFER_BLENDING`, `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT` | флаги | объявлены `true` | — |
| `IRIS_FEATURE_*` env defines | валидные optional-флаги становятся define | `implemented` (`ShaderPack:179-183`) | — |
| Entity/block-entity id: `entityId`, `blockEntityId`, `heldItemId`, `itemId`, `entityColor` | entity render context | `partially implemented` (`entityColor` — заглушки; id не всегда доходят) | B-05 (старая матрица) |

---

## 2. Таблица паков: версия, фичи, директивы, программы

Колонки: `req` — `iris.features.required`, `opt` — `iris.features.optional`;
`uni/img/buf` — число строк `uniform.*` / `image.*` / `bufferObject.*` в `.properties`;
«особые программы» — то, что выходит за базовый набор `gbuffers_*`/composite/final/shadow.

| Пак | #version | req | opt | uni/img/buf | Особые программы | Примечания |
| --- | --- | --- | --- | --- | --- | --- |
| Aurora Fantasy.5.6 | 330 | — | — | 21 / 0 / 0 | `prepare`, `gbuffers_line`, `gbuffers_hand_water`, `dh_*`, `voxy_*` | `particles.before.deferred=true`; `size.buffer.colortex7/10/11/15`; `texture.*` ×8; 3 material-map файла |
| Bliss_v2.1.2_(Chocapic13_Shaders_edit) | 120,330,430 | — | ENTITY_TRANSLUCENT REVERSED_CULLING COMPUTE_SHADERS CUSTOM_IMAGES BLOCK_EMISSION_ATTRIBUTE | 36 / 10 / 0 | `shadowcomp`, `gbuffers_textured_lit`, `gbuffers_block_translucent`, `gbuffers_entities_translucent`, `gbuffers_hand_water` | `perBufferBlend` ×7; `shadowBlockEntities=false`; compute 6 |
| BSL_v10.1.8 | (v10) | — | CUSTOM_IMAGES FADE_VARIABLE | 28 / 30 / 0 | `shadowcomp`, `gbuffers_entities_translucent`, `voxy_*` | `mc_chunkFade` ×2; `imageStore` ×5, compute 3; `program.*` ×24 |
| BSL_v8.4.01 | 120 | — | — | 28 / 0 / 0 | `gbuffers_clouds`, `dh_*` | `program.*` ×20; `shadowEntities=false` |
| ComplementaryReimagined_r5.5.1 | (см. аудит) | — | CUSTOM_IMAGES | 17 / 22 / 0 | `shadowcomp`, `gbuffers_line`, `gbuffers_clouds`, `dh_*` | `imageStore` ×10, compute 3; `shadowBlockEntities=false` |
| ComplementaryUnbound_r5.2.2 | (см. аудит) | — | CUSTOM_IMAGES | 17 / 16 / 0 | `shadowcomp`, `gbuffers_line`, `gbuffers_clouds`, `dh_*` | `imageStore` ×10, compute 3 |
| Mellow-v3.5 | (см. аудит) | — | CUSTOM_IMAGES BLOCK_EMISSION_ATTRIBUTE | 17 / 10 / 0 | **`begin`** (`begin.csh`), `clrwl_gbuffers`, `clrwl_shadow`, `gbuffers_textured_lit` | `texture.*` ×21; `size.buffer.gaux2/colortex9`; `program.*` ×60; sun/moon/clouds off |
| Noble v1.9.9 | (см. аудит) | **SSBO COMPUTE_SHADERS** | — | 14 / 0 / 2 | `prepare`, `gbuffers_block_translucent`, `gbuffers_entities_translucent`, `gbuffers_hand_water`, `voxy_*` | `std430` ×2, compute 18; `perBufferBlend` ×9; `size.buffer` много; без `item.properties` |
| Pastel-Shaders-Universal-v1.200 | (см. аудит) | — | — | 27 / 0 / 0 | `gbuffers_shared/entities_glowing` | `sun.enabled=!ROUND_SUN_MOON`; `program.*` ×17 |
| photon_v1.4 | (см. аудит) | — | CUSTOM_IMAGES ENTITY_TRANSLUCENT | 53 / 18 / 0 | `prepare`, `shadowcomp`, `gbuffers_block_translucent`, `gbuffers_entities_translucent`, `clrwl_*`, `voxy_*` | `size.buffer.colortex4=192x108`; `perBufferBlend` ×13; `program.*` ×78 |
| RenderPearl v2.8.0-beta.4 | (см. аудит) | **BLOCK_EMISSION_ATTRIBUTE COMPUTE_SHADERS CUSTOM_IMAGES ENTITY_TRANSLUCENT PER_BUFFER_BLENDING SEPARATE_HARDWARE_SAMPLERS SSBO** | FADE_VARIABLE | 17 / 2 / 42 | `gbuffers_block_translucent`, `gbuffers_entities_translucent`, `gbuffers_hand_water`, `clrwl_*`, `voxy_*` | `std430` ×5, compute 30; `perBufferBlend` ×16; `mc_chunkFade` ×2; нет `final` |
| Reverie v1.0 | (см. аудит) | **SSBO CUSTOM_IMAGES SEPARATE_HARDWARE_SAMPLERS HIGHER_SHADOWCOLOR** | REVERSED_CULLING BLOCK_EMISSION_ATTRIBUTE FADE_VARIABLE | 17 / 15 / 2 | **`begin`**, `gbuffers_block_translucent`, `gbuffers_entities_translucent`, `gbuffers_hand_water`, `dh_*` | `std430` ×2, compute 23; `perBufferBlend` ×8; `mc_chunkFade` ×2; `program.*` ×87 |
| Shrimple_v0.12 | (см. аудит) | **COMPUTE_SHADERS CUSTOM_IMAGES** | ENTITY_TRANSLUCENT TESSELATION_SHADERS SEPARATE_HARDWARE_SAMPLERS REVERSED_CULLING SSBO | 13 / 31 / 19 | `prepare`, `final`, `shadow`, **`.gsh/.tcs/.tes`**, `gbuffers_block_translucent`, `gbuffers_entities_translucent`, `gbuffers_line`, `gbuffers_hand_water`, `gbuffers_clouds`, `gbuffers_beaconbeam` | `std430` ×0 при `SSBO`; compute 58; `imageStore` ×19; `cloudTime` ×40; `program.*` ×192 |
| Sildur's Enhanced Default v1.18 Fancy | (см. аудит) | — | — | 1 / 0 / 0 | только `gbuffers_textured` + sky/clouds; `dh_*` | `mc_Entity` ×56; `gcolor`/`gnormal` legacy |
| Sildur's Vibrant Shaders v1.541 Extreme | (см. аудит) | — | — | 3 / 0 / 0 | `gbuffers_terrain`, `gbuffers_water`, `gbuffers_block`, `gbuffers_spidereyes`, `gbuffers_armor_glint`, `gbuffers_weather`, `dh_*` | `mc_Entity` ×138; нет entities/hand (fallback); `gaux1/gaux4` |
| Sildurs-Fabulous-Shaders-Mod-All-Versions | — | — | — | — | — | **не шейдерпак** (ресурспак) — игнорировать |
| Solas Shader V3.9 | (см. аудит) | — | CUSTOM_IMAGES | 14 / 15 / 0 | `shadowcomp`, `gbuffers_clouds`, `clrwl_*`, `voxy_*` | `imageStore` ×3, compute 3; `wetness` ×77 |
| Sundial Lite v1.2.0 | (см. аудит) | — | — | 17 / 0 / 0 | `gbuffers_clouds`, `gbuffers_hand_water`, `clrwl_*`, `voxy_*` | `perBufferBlend` ×5; `shadowMapResolution`/`shadowDistance`; `sun=false` |
| superDuperVanilla | (см. аудит) | — | — | 23 / 0 / 0 | `gbuffers_line`, `gbuffers_clouds`, `dh_*` | `perBufferBlend` ×21; `particles.ordering=after`; много `alphaTest.*=off` |
| §lE-LITE shaders 5.1.3 | (см. аудит) | — | — | 26 / 0 / 0 | `prepare`, `gbuffers_line`, `gbuffers_hand_water`, `voxy_*` | `particles.before.deferred=true`; `texture.*` ×14; `shadowEntities=true` |

`§` в имени E-LITE — U+00A7; путь собирать через `[char]0x00A7`.

---

## 3. Таблица паков: GLSL-атрибуты, uniform-ы, директивы рендера

| Пак | `mc_Entity` | `mc_midTexCoord` | `at_tangent` | `at_midBlock` | `mc_chunkFade` | `particles.ordering` | `shadow*` директивы |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Aurora | 43 | 2 | 3 | — | — | `before.deferred` | `shadowPlayer/Entities` true |
| Bliss | 47 | 8 | 14 | 9 | — | — | `shadowBlockEntities/Entities=false`, `shadowPlayer=true` |
| BSL v10.1.8 | 17 | 23 | 29 | 2 | **2** | `mixed` | `shadowEntities/BlockEntities=false` |
| BSL v8.4.01 | 15 | 21 | 25 | — | — | `mixed` | `shadowEntities/BlockEntities=false` |
| Comp. Reimagined | 7 | 17 | 21 | 3 | — | `mixed` | `shadowEntities/BlockEntities=false`, `shadowPlayer=true/false` |
| Comp. Unbound | 6 | 17 | 21 | 3 | — | `mixed` | `shadowEntities/BlockEntities=false`, `shadowPlayer=true/false` |
| Mellow | 30 | 54 | 56 | 6 | — | `mixed` | `shadowEntities/BlockEntities=false` |
| Noble | 6 | 6 | 7 | 4 | — | `mixed` | (нет явных) |
| Pastel | 50 | 18 | 24 | — | — | — | — |
| photon | 5 | 13 | 5 | 2 | — | — (по скану) | `shadowEntities/BlockEntities=false` |
| RenderPearl | 8 | 5 | 3 | 3 | **2** | `mixed` | `shadowEntities/BlockEntities=false`, `shadowPlayer=true` |
| Reverie | 6 | 8 | 3 | 9 | **2** | `mixed` | `shadowEntities/BlockEntities=false` |
| Shrimple | 6 | 9 | 24 | 19 | — | `mixed` | `shadowTerrain/Entities/BlockEntities=true` |
| Sildur's Enhanced | 56 | 4 | 4 | — | — | — | — |
| Sildur's Vibrant | 138 | 12 | 24 | — | — | — | — |
| Solas | 24 | 11 | 21 | 2 | — | `mixed` | `shadowEntities/BlockEntities=false`, `shadowPlayer=true` |
| Sundial | — | — | — | — | — | — | (нет) |
| superDuperVanilla | 21 | 10 | 15 | 8 | — | `after` | `shadowBlockEntities/Entities=false`, `shadowPlayer=true` |
| E-LITE | 26 | 3 | 7 | — | — | — (`before.deferred`) | `shadowEntities=true/false` |

Числа — количество вхождений токена в GLSL пака (скан 2026-12-14), а не гарантия использования
в каждой программе. `mc_Entity`/`mc_midTexCoord`/`at_tangent`/`at_midBlock` приходят из
расширенного вершинного формата чанков (R-10, Relictium) и биндингов A-01; `mc_chunkFade`
порт **не объявляет**.

---

## 4. Что это значит по пакам (состояние на 2026-12-14)

| Пак | В клиенте | Что мешает / на что смотреть |
| --- | --- | --- |
| Complementary Unbound r5.2.2 | `verified 2026-11-16` (тени, `[SHADOWCULL] DEFAULT`), опции-гейт `verified 2026-11-13` | B-03 (dispatch `shadowcomp.csh`), B-04 (`image.*`), P-01 (NaN руки), R-04 (`BIOME_*`) |
| Complementary Reimagined r5.5.1 | `unverified` (в клиенте не грузился после фикса опций) | B-03, B-04 |
| BSL v10.1.8 | `verified 2026-11-14` (тени/`/time set 6000`) | нужен `mc_chunkFade` (FADE_VARIABLE) и `image.*` (CUSTOM_IMAGES); `particles.ordering=mixed` |
| BSL v8.4.01 | `unverified` | зависимости те же, что у v10 без `image.*`/`mc_chunkFade` |
| Aurora Fantasy 5.6 | `verified 2026-12-12` (вход в мир, без ошибок миксинов/компиляции; GL 1282 после shadow pass — `unverified`) | `prepare`; проверить `[GLCHK]` post-shadow |
| Mellow v3.5 | `verified 2026-11-12` (shadow map), V-02 открыт | `begin`; `image.*`; `BLOCK_EMISSION_ATTRIBUTE`; raw-текстуры B-05 |
| Sundial Lite v1.2.0 | `unverified` | A-01 (индексы атрибутов 10/11/12/13), B-05 |
| Pastel v1.200 | `unverified` | наследует BSL-путь |
| photon v1.4 | `unverified` (симптомы «дублированные квадранты», «ночь днём») | `image.*` (18), custom uniforms (53, парсер уже есть), `gbuffers_block_translucent`, raw-текстуры B-05, `shadowcomp.csh` |
| Bliss v2.1.2 | `unverified` | `image.*` (10), `gbuffers_block_translucent`, `shadowcomp.csh`, SSBO-путь, `BLOCK_EMISSION_ATTRIBUTE` |
| Noble v1.9.9 | `unverified`; **отклоняется** (required `SSBO COMPUTE_SHADERS`) | B-07 (SSBO), B-09 (флаги), B-08 (16-bit storage) |
| RenderPearl v2.8.0-beta.4 | `unverified`; **отклоняется** (7 required-флагов) | B-04/B-07/B-09/B-11; GLSL 4.40 `component=` — вне области 1.12.2 |
| Reverie v1.0 | `unverified`; **отклоняется** (required `SSBO CUSTOM_IMAGES SEPARATE_HARDWARE_SAMPLERS HIGHER_SHADOWCOLOR`) | B-04/B-07/B-09 (`HIGHER_SHADOWCOLOR`), `begin`, `mc_chunkFade` |
| Shrimple v0.12 | `unverified`; **отклоняется** (required `COMPUTE_SHADERS CUSTOM_IMAGES`) | B-04, B-09; tessellation `.tcs/.tes`; `cloudTime` |
| Sildur's Enhanced Default / Vibrant Extreme | Vibrant: `verified 2026-11-11` по `[SHADOWX]`, баги C-03 открыты | `mc_Entity` (138 у Vibrant), форматы `gaux1/gaux4` |
| Solas V3.9 | `unverified` | `image.*` (15), `shadowcomp.csh`, `gbuffers_clouds` |
| superDuperVanilla | `unverified` | `perBufferBlend` ×21, `particles.ordering=after` |
| §lE-LITE 5.1.3 | `unverified` | `prepare`, `gbuffers_line`, `GL_EXT_gpu_shader4/ARB_gpu_shader5` (B-08) |
| Sildurs-Fabulous (папка) | — | ресурспак, не шейдерпак |

---

## 5. Где смотреть детали

- Матрица паритета по подсистемам: `docs/iris-parity-matrix.md`.
- Карточки B-03…B-11, A-01/A-02, R-02, P-01, R-04: `docs/kanban.md`.
- План по теням и атрибутам чанков: `docs/plan-2026-11-16-shadow-and-chunk-attributes.md`.
- Relictium (формат чанк-вершин): `I:\MINECRAFT_MODS\Relictium\docs\plan-2026-11-16-chunk-vertex-attributes.md`.
- Сырые данные скана: `docs/tmp_feature_scan.txt`, `docs/tmp_shader_audit.txt`.
