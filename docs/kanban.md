# Shader-pack compatibility Kanban — Oculus 1.12.2

Mission: make Oculus 1.12.2 (Forge) **mostly compatible with the shader packs that work on modern
Sodium + Iris**, without faking unimplemented behaviour. A pack "works" only when it loads and renders
the same effect graph as on the reference; statuses below are explicit about what was proven.

Reference trees (priority set by the user, 2026-11-10):
- **Behaviour:** `I:\MINECRAFT_MODS\Iris` — newest Iris, always; `common\src\main\java\net\irisshaders\iris`.
- **Implementation ideas:** `I:\MINECRAFT_MODS\Oculus` — newest Oculus, **1.20.1 / Forge 47.1.105**;
  `src\main\java\net\irisshaders\iris`. Check here first for *how* to build a feature, but it targets
  newer Forge/NeoForge APIs that may not exist on 1.12.2: port the mechanism, not the signatures.
- **Port baseline / 1.16.5:** `I:\MINECRAFT_MODS\Oculus_forked_1_12\Oculus-1.16.5` — still on disk
  (MC 1.16.5, Forge 36.2.29); only the temporary `%TEMP%\opencode\iris-upstream` copy was deleted.
- Packs audited: `I:\MINECRAFT_MODS\Shaders_examples` (16 directories, 15 real packs + 1 resource pack).

Status vocabulary: `implemented` · `partially implemented` · `parsed only` · `compiled only` ·
`unverified` · `verified <date>` · `DEAD <what was refuted>`.

---

## Checkpoint

| Item | Value |
| --- | --- |
| Last deployed (working) jar | `oculus-mc1.12.2-0.1.jar`, 09.11.2026 21:46, 3 076 592 B |
| Binary checkpoint | `oculus-mc1.12.2-0.1.jar.bak-20261110-1414-checkpoint` (same bytes) |
| Source checkpoint | commit + tag `checkpoint-2026-11-10` **once `compileJava` passes** (tree contains the untested `[HANDUNI]`/`c5` probes) |
| Scope actually verified on 09.11 | Complementary Unbound/Reimagined + Sildur's held-item render; Unbound hand NaN reproduced; Reimagined/Sildur's hand finite |

Do not treat the checkpoint as "all packs work". It proves the pipeline starts and the three tested
packs render; it says nothing about the other 12 directories.

---

## Modern parity & GUI — active, 2026-12-15

Цель: поведение как в modern Iris/Oculus для 19 каталогов `Shaders_examples`.
Справочник: `docs/shader-pack-interactions.md`. План: `docs/plan-2026-12-15-modern-parity-and-gui.md`.

**Правило коммитов:** каждый воркер коммитит только свои файлы, сообщение начинается с ID
карточки, например `M-09: fix compositeCompute loop bound` / `UI-01: preserve declared option value order`.
Перед коммитом `git status --short`; чужие изменения не добавлять.

### Волна 1 — запущена 2026-12-15 (воркеры)

| ID | Size | Паки | Задача | Состояние | Воркер / файлы | Приёмка |
| --- | --- | --- | --- | --- | --- | --- |
| UI-01 | S | все | Порядок значений опций как объявил пак (не `low-ultra-high-medium`) | `compiled only` (deployed 2026-12-15, commit `163c047db`; in-client `unverified`) | oculus-porter-gui; `ProfileSet`, `OptionSet`, `OptionAnnotatedSource`, `StringOption`, `MergedStringOption`, `ShaderPackOptions`, `OptionMenuContainer`, `StringElementWidget` | порядок `[LOW MEDIUM HIGH ULTRA]` сохранён |
| UI-02 | M | все | Меню шейдеров: прозрачный фон как Sodium/modern, без земли | `compiled only` (deployed 2026-12-15, commit `163c047db`; in-client `unverified`) | oculus-porter-gui; `ShaderPackScreen`, `IrisObjectSelectionList`, `OculusConfigGui`, `FeatureMissingErrorScreen` | нет `drawDefaultBackground()` с землёй; панели полупрозрачные |
| UI-03 | S | все | Кнопки настроек не всегда нажимаются с первого клика | `compiled only` (deployed 2026-12-15, commit `3f523849a`; in-client `unverified`) | oculus-porter-gui; `IrisObjectSelectionList`, `ShaderPackScreen`, `ElementRowEntry` | первый клик срабатывает по всей площади кнопки |
| UI-04 | S | все | При переходе на вкладку/экран сразу активен курсор и ползунок «тянется» без клика | `compiled only` (deployed 2026-12-15, commit `3f523849a`; in-client `unverified`) | oculus-porter-gui; `SliderElementWidget`, `AbstractElementWidget`, `ShaderPackOptionList` | после смены экрана нет активного drag/курсора до нажатия |
| M-10 | S | BSL v10, RenderPearl, Reverie | Вставить `const float mc_chunkFade = -1.0;` в vertex-программы | `compiled only` (deployed 2026-12-15, commit `9d7ac08f2`; in-client `unverified`) | oculus-porter-uniforms; `CompatibilityTransformer.java` | шейдеры с `mc_chunkFade` компилируются |
| M-12 | S | Shrimple | Uniform `cloudTime` (`PER_TICK`) | `compiled only` (deployed 2026-12-15, commit `9d7ac08f2`; in-client `unverified`) | oculus-porter-uniforms; `IrisExclusiveUniforms.java` | uniform зарегистрирован и меняется |
| M-07 | M | Bliss, Noble, photon, RenderPearl, Reverie, Shrimple | Парсинг `gbuffers_block_translucent` (`ProgramId.BlockTrans`, getter, fallback→Block) | `compiled only` (deployed 2026-12-15, commit `197dc2f4f`; parsed only; проводка pending) | oculus-porter-programs; `ProgramSet`, `loading/**` | программа читается; маршрут в `DeferredWorldRenderingPipeline` |
| M-08 | M | Mellow, Reverie | Парсинг `begin` (ProgramSet array + compute + getters) | `compiled only` (deployed 2026-12-15, commit `197dc2f4f`; parsed only; рендер pending) | oculus-porter-programs; `ProgramSet`, `ProgramGroup`, `ProgramArrayId` | `begin` вызывается до prepare |
| M-09 | S | любой | `ProgramSet` compositeCompute: граница цикла `deferred.length` → `composite.length` | `compiled only` (deployed 2026-12-15, commit `197dc2f4f`) | oculus-porter-programs; `ProgramSet.java` | нет AIOOBE на паках с deferred > composite |
| M-01 | S | Noble, RenderPearl, Reverie, Shrimple | `FeatureFlags`: регистр/`TESSELATION_SHADERS`, `REVERSED_CULLING`, `FADE_VARIABLE`, `HIGHER_SHADOWCOLOR`, `CUSTOM_IMAGES`, `BLOCK_EMISSION_ATTRIBUTE` | `compiled only` (deployed 2026-12-15, commits `143578e5a` + `7a0690adb`); ещё нет `SSBO` (M-03), `TESSELATION_SHADERS` (M-06) | main; `features/FeatureFlags.java` | optional-фичи получают define; неизвестный required не проходит |
| M-11 | M | BSL ×2, Comp ×2, Mellow, Noble, RenderPearl, Reverie, Shrimple, Solas, superDuperVanilla | Парсинг `particles.ordering` + фазы MIXED/AFTER/BEFORE | `compiled only` (deployed 2026-12-15, commit `6a3dea350` + `491b54c27`; in-client `unverified`) | oculus-porter-particles; `ParticleRenderingSettings`, `ShaderProperties`, `PackDirectives`, `fantastic/**`, `mixin/**` | директива читается; фазы вызываются; миксины применяются в клиенте |
| DEF-15 | — | все | Разбор симптомов 2026-12-15 → `docs/analysis-2026-12-15-reported-shader-defects.md` | `implemented` (commit `9278ebc5f`) | oculus-porter-research | таблица симптом→подсистема→проверка |

### Волна 1 — инструкция воркерам (отправлена 2026-12-15)

- `oculus-porter-gui` — UI-01, UI-02.
- `oculus-porter-uniforms` — M-10, M-12.
- `oculus-porter-programs` — M-07, M-08, M-09.
- `oculus-porter-particles` — M-11.
- `oculus-porter-research` — DEF-15.

### Волна 2 — запущена 2026-12-15 (воркеры)

| ID | Size | Паки | Задача | Зависит от | Приёмка |
| --- | --- | --- | --- | --- | --- |
| M-01 | S | Noble, RenderPearl, Reverie, Shrimple | `FeatureFlags`: нормализация регистра, alias `TESSELATION_SHADERS`; добавить `REVERSED_CULLING`; `FADE_VARIABLE` после M-10 | M-10 | optional-фичи дают `IRIS_FEATURE_*`; required неизвестные не считаются supported |
| M-02 | M | Bliss, BSL v10, Comp ×2, Mellow, photon, RenderPearl, Reverie, Shrimple, Solas | `image.*` парсер + `GlImage`/`ImageClearPass`/привязка + флаг `CUSTOM_IMAGES` | `compiled only` (deployed 2026-12-15, commits `1ee88804f`, `7a0690adb`, `28df9dec4`; in-client `unverified`) — `oculus-porter-images` | B-04/B-10; `glGetError()==0` на Unbound ULTRA |
| M-03 | L | Noble, RenderPearl, Reverie, Shrimple | `bufferObject.*` + SSBO + флаг `SSBO` | — | B-07 |
| M-04 | S | Reverie | `HIGHER_SHADOWCOLOR`: 8 shadowcolor (`shadowcolor0..7`) + флаг | `compiled only` (deployed 2026-12-15, commits `a584ccf64`, `7a0690adb`; in-client `unverified`) — `oculus-porter-shadowcolor` | `MAX_SHADOW_COLOR_BUFFERS` по флагу |
| M-05 | M | RenderPearl (+ Bliss, Mellow, Reverie optional) | `at_midBlock.w` = emission + флаг `BLOCK_EMISSION_ATTRIBUTE` | `compiled only` (deployed 2026-12-15, commits `1ab20f0c8`, `19e1b973f`, `7a0690adb`; in-client `unverified`) — `oculus-porter-emission` | B-11 |
| M-06 | L | Shrimple | `.tcs/.tes` + флаг `TESSELATION_SHADERS` | — | шейдеры собираются, флаг честный |
| M-13 | S | Comp (VERYHIGH+), photon, Bliss | Dispatch `shadowcomp.csh` | — | B-03 |
| M-14 | S | Complementary | Custom uniforms: `Unknown variable: BIOME_*` | — | R-04 |
| M-15 | M | Mellow, Sundial, photon | Сырые текстуры `.bin` | — | B-05 |
| M-16 | S | Sundial | Индексы атрибутов (A-01) | — | A-01 |
| M-17 | S | все с `mc_Entity` | fallback `Block.getIdFromBlock` (A-02) | — | A-02 |
| M-18 | M | Comp, Shrimple, Solas, Sildur's | Entity render context ids | — | B-05 (старая) |

### Прочее — 2026-12-12/15

| ID | Size | Паки | Задача | Состояние | Приёмка |
| --- | --- | --- | --- | --- | --- |
| FX-01 | S | все (фейерверк) | Удалён `MixinFireworkSparkParticle` (принудительно `getFXLayer()==1`, подозревался в `Invalid call to Particle.setMiscTex`); ванильный слой искры сохранён, перехват `renderParticles` оставлен | `implemented`, развёрнут 2026-12-15, в клиенте `unverified` | фейерверк с хвостом не вызывает `setMiscTex` |

### Волна 2 — хвосты после воркеров

- M-04: `DeferredWorldRenderingPipeline` всё ещё хардкодит drawbuffers теневого FBO `{0,1}` — программы, пишущие в `shadowcolor2+` (Reverie `shadow_water.fsh`), не заполнят их; `shadow_water` программы в порте нет; `OptionAnnotatedSource.VALID_CONST_OPTION_NAMES` знает только `shadowcolor0/1` (GUI-опции). Вынести в отдельные карточки после сборки.
- M-05: `IrisVertexFormats.MID_BLOCK_ELEMENT` (vanilla BufferBuilder/entity path) остался 3 байта; `MixinChunkOneshotGraphicsState` не биндит `at_midBlock`.

### Волна 2 — новые ошибки компиляции (лог 2026-12-15 22:33–22:41)

| ID | Size | Паки | Симптом | Задача | Приёмка |
| --- | --- | --- | --- | --- | --- |
| M-19 | M | Shrimple | `prepare2.csh`: `undefined variable "gbufferModelViewInverse"`, `"sunPosition"`, `"shadowLightPosition"`, `"localSunDirection"` (compute-программа); Shrimple прошёл required-флаги и упал на компиляции | выяснить, откуда modern Iris/Oculus даёт compute-программам стандартные uniform-объявления (в `Shrimple/shaders/program/prepare_sky.csh` их нет; включаемые `fog_render.glsl`/`fog_volume.glsl` их используют). Сверить с modern: `ProgramSet`/препроцессор/`IrisDefines` и `prepare_sky.csh` vs эталонный пак; проверить, не теряет ли порт `#include` или define-ветку compute | `prepare2.csh` компилируется без `C1503` |
| M-20 | S | BSL v10.1.8 | `composite7.fsh`: `error C7548: '%' requires "#extension GL_EXT_gpu_shader4 : enable"` (пак `#version 120`) | как modern Iris/OptiFine обходится с `%` в GLSL 120: добавить `#extension GL_EXT_gpu_shader4 : enable` или переписать int-`%`/`mod` в трансформере; сверить с эталоном (OptiFineSrc G5) | `composite7.fsh` компилируется |
| M-21 | S | sildurs-vibrant-shaders-v1.22-medium | `[TERRAIN FEED] pass=SOLID override=null vertexType=HFPModelVertexType extended=false` — террейн без Iris-программы | проверить fallback в `IrisChunkProgramOverrides`/ProgramSet: у пака нет `gbuffers_terrain`, должен сработать fallback (textured_lit→textured→basic), а не null; сверить с modern `ProgramFallbackResolver` | `override` не null, либо объяснено, почему пак не подходит |

### Волна 3 — проводка и баги из разбора DEF-15

Карточки появятся из `docs/analysis-2026-12-15-reported-shader-defects.md` (Sundial, Sildur's, Complementary, Aurora, Pastel, Solas, photon, E-LITE, Mellow, глубина воды со стороны).

---

## Visual defects — active, 2026-11-12

| ID | What | State | Next |
| --- | --- | --- | --- |
| V-01 | Pink/magenta streak coming from the sun, visible with every pack | `unverified`; DEAD: `debugTerrainView` setting, the `[SKYPATH]` mixin alone, `IrisLogging`. `sunPathRotation` set to 0 in-client (log: `sun=0.0`) and the user reports no visual change, so the sky-rotation injection is the next candidate to mark DEAD once the line is confirmed still visible | confirm the line at `sun=0.0`; in the 16:25–16:27 screenshots it shares the screen corner with the giant black `gbuffers_hand` cube, so check whether it is hand geometry, not sky |
| V-02 | Random per-block darkening / banding on snow, tied to Mellow `DYNAMIC_SHADOWS`, changes with camera rotation | shadow map itself `verified 2026-11-12` in-client (`[SHADOWMAP]`): 82.7% occluded, depth 0.3968–0.5679 = Mellow's `distort(z*0.2)` band, `mv3==glMv3`, `pj==glPj`; DEAD: empty map, wrong depth range, uniform-vs-raster mismatch. Remaining: pack-side PCF dither `dither(gl_FragCoord.xy)` + TAA history | `SHADOW_FILTER=0` and `SHADOW_MAP_RESOLUTION=2048` in Mellow: if banding persists, probe TAA/history next, not `ShadowRenderer` |

Related but distinct, already closed: horizon band (fixed and confirmed 2026-11-03), GL 1282 flood
(verified 2026-10-24 as one invalid operation per frame in the main pass, not the shadow pass).

---

## Regressions and parity gaps — 2026-11-13

| ID | What | State | Next |
| --- | --- | --- | --- |
| R-01 | Complementary Unbound/Reimagined renders fully vanilla: pipeline falls back after `Failed to compile COMPUTE shader for program shadowcomp.csh`, `error C1503: undefined variable "voxel_sampler"` | root cause `verified 2026-11-12` from the log: stored `COLORED_LIGHTING=384` reached the `shaders.properties` preprocessor while `IRIS_FEATURE_CUSTOM_IMAGES` (unsupported here) makes GLSL compile the option as 0, so `shadowcomp` stayed enabled with an undeclared uniform. Fix **`verified 2026-11-13`** for Unbound r5.2.2 (log 18:15:26–18:15:28: one `[OPTION-GATE] … COLORED_LIGHTING` line, `Installed shader pipeline`, zero compute/pipeline failures); Reimagined r5.5.1 was not loaded in that session, so it stays `unverified` | load Reimagined once and confirm the same three log facts |
| R-04 | Complementary logs five caught `Unknown variable: BIOME_NETHER_WASTES / BIOME_CRIMSON_FOREST / BIOME_WARPED_FOREST / BIOME_BASALT_DELTAS / BIOME_SOUL_SAND_VALLEY` from `CustomUniforms.<init>` (`DeferredWorldRenderingPipeline:184`, `ExpressionResolver:226`); pipeline still installs | `unverified` — which uniforms are lost is unknown; the names look like 1.16+ biome ids the 1.12.2 resolver cannot map | check by `port-docs`/`mc-source` how `BiomeUniforms`/`CustomUniforms` name biomes in 1.12.2; no fix before the exact symbol is known |
| R-02 | `shadow.culling = reversed` is rejected: `Unexpected value for boolean key shadow.culling … got reversed` | **`implemented 2026-11-16`, `unverified` in-client.** The 2026-11-15 row claimed "all four packs declare `reversed`" — **DEAD**: the actual per-pack scan is BSL `reversed`, Complementary Unbound/Reimagined `reversed`, Bliss `reversed`, Mellow `reversed`, photon `reversed`, Reverie `reversed`, Shrimple `reversed`, Solas `reversed`; Aurora `true`, E-LITE `true` (they already took the advanced branch); Sundial none. The earlier 4/4 claim came from a log-grep that attributed each warning to the pack loaded at the same second, i.e. the *previous* pack. BSL is `reversed`, is rejected today, and is `verified` working — so the rejection is **not** the cause of camera-bound shadows. The parity gap is still real (9 packs silently get distance-only instead of the frustum they asked for), and the fix is now in: `ShadowCullState {DEFAULT, ADVANCED, REVERSED, DISTANCE}`, the modern Oculus mapping (`true`→ADVANCED, `false`→DISTANCE, `reversed`→REVERSED), `voxelDistance`, `ReversedAdvancedShadowCullingFrustum`, DEFAULT branch = advanced (no more port-only distance fallback) | check `[SHADOWCULL] state=` per pack in the next run: packs above must read `REVERSED`, Aurora/E-LITE `ADVANCED`, Sundial `DEFAULT`; no `Unexpected value … shadow.culling` warning |
| R-03 | User reports a "global shadow that does not follow the sun/moon" | `unverified`; screenshots not available to the agent; `[SHADOWX]`/`[SHADOWMAP]` on 12.11 prove the map, depth band and matrices correct and camera-independent | ask three facts: does the shadow direction match the sun's position in the sky, is it striped/blocky, is it a ground shadow or a full-frame darkening; no new probe before the answers |

## New active cards — 2026-11-15 (from the user’s four live symptoms)

| ID | Size | Packs | Symptom | Task | Acceptance |
| --- | --- | --- | --- | --- | --- |
| C-01 | M | 9 packs declare `reversed`; Aurora/E-LITE `true`; Sundial none | shadows tied to camera position | **= R-02.** The four-state `shadow.culling` port is **`implemented 2026-11-16`** (`ShadowCullState`, `ReversedAdvancedShadowCullingFrustum`, `voxelDistance`, DEFAULT→advanced), jar `14D98C35…` deployed. The original "root cause" claim (rejection → camera-bound) is **DEAD** — see R-02. What remains unproven is the symptom itself: with the fix every pack gets the frustum it asked for, so the next run separates "the pack was silently downgraded" from "the frustum is wrong" | `[SHADOWCULL]` matches the pack's directive; no rejection warning; then, on the pack(s) the user actually saw it in, shadows must stay world-fixed. If they still follow the camera, the frustum branch is exonerated and the next suspect is the **grid snap** in `ShadowMatrices.createModelViewMatrix` (intervalSize / camera translation), not culling |
| C-02 | S | Sundial | shadow map 97% empty (`[SHADOWGRID] nothing=21`) | **= A-01.** `Sundial Shadow.vert:122` computes `isTransparent` via `textureLod(gtexture, mc_midTexCoord.st + 1e-6)` and `:129` adds `shadowOffset.xy` **directly to `gl_Position.xy`**; our broken bind (layout 10/11 vs VAO 8/7) makes `mc_midTexCoord` read `(0,0)` ⇒ atlas-corner texel ⇒ `shadowOffset.x = -1` for most vertices ⇒ the whole scene is pushed off the shadow map | implement A-01 (10/11/12/13 binds + audit); Sundial occupancy rises from 9.7 %, `nothing` falls from 21 |
| C-03 | S→M | Sildur's Vibrant Extreme | per-block random darkening | Sildur engine-side state is `verified` good: `[SHADOWGL] cmpMode=34894 cmpFunc=515 LINEAR hwf=true`, `[SHADOWMAP]` band 0.35–0.71, `rawCorrect=4-6`, `phantom=5-9`, nothing 0–2 — so the map and compare path are fine; remaining suspects are pack-side (`composite.fsh:1118-1144` dithered PCF with `shadowFilterDepth`/`Nearshadowplane` constants, `shadowtex1` vs `shadowtex0` difference for coloured shadows) or depth-precision acne vs their `pbias`. Probe first, do not guess: add a one-shot `[SILDSHADOW]` that, at the centre screen pixel, prints `shadowpos`, the sampled `shadowtex0` depth and `shading.x/y` mid-composite by hooking the uniform/sampler journal — or simpler, verify by `SHADOW_FILTER=0`/`shadowMapResolution` pack menus first | user confirms the noise is gone on default profile; the failing mechanism is named in the evidence log, whichever side it is |
| C-04 | S | Complementary Unbound (and any pack gating on lava) | no depth/opacity inside lava, perfect vision | `isEyeInWater` path is `verified` correct (`CommonUniforms.isEyeInWater` → Material.WATER=1, LAVA=2). Pack dispatch is `verified` material-cascade: `lib/materials/materialHandling/terrainMaterials.glsl:228-232` (`mat < 10068` → … else Lava) and `mainFog.glsl:253` `isEyeInWater == 2 → DoLavaFog`. Vanilla 1.12.2 translucent writes depth (`RenderGlobal.renderBlockLayer`, no depthMask(false) on that layer). Remaining unknown = whether our fluid vertices carry `mat = 10068`: extend the TEMPORARY `[MATID]` probe (`MixinChunkBuildBuffers:78`) to also fire once for `Blocks.LAVA`/`FLOWING_LAVA`, run Complementary, read the id | `[MATID] lava state=… blockId=10068`; if the id is right, next step is the pack-side depth consumption (`lViewPos` / depthtex), to be probed separately |
| C-05 | M | all | settings GUI: shader options live on our own screen, not inside Sodium's | Port modern Iris’s integration shape (reference: `IrisConfig.registerConfigLate` — `ConfigEntryPoint` adds an “Iris” page with icon/color theme, option groups bound to `IrisVideoSettings`, plus `registerOptionOverlay` disabling irrelevant Sodium options). Relictium has no `ConfigEntryPoint` API (it is Sodium 0.1-line: `SodiumOptionsGUI` + `OptionPage`), so the port is: our existing `MixinSodiumOptionsGUI` currently only adds a page that redirects to the standalone `ShaderPackScreen` — extend it to host the pack's own option groups (`OptionMenuConstructor` / `IrisElementRow` / `ShaderPackOptionList` widgets already exist in-tree) as a real `OptionPage` inside Sodium's screen | shader pack settings editable from the Sodium video-settings screen without leaving it; no regression on the standalone screen |

Order: **C-01 → C-02 → C-04 probe → C-03 → C-05.** C-01 and C-02 are the two known root causes
behind the user's shadow reports; C-04 is one probe line; C-03 needs one live run to even hypothesize;
C-05 is independent UI work.

---

## Attribute contract — OptiFine 1.12.2 parity (2026-11-15)

Why this is its own section: the port copied Iris 1.16.5's attribute indices, but packs that run on
1.12.2 were written against **OptiFine's** contract, and GLSL `layout(location=)` (legal from
`#version 330`, which our 4.6-compat context compiles happily) **overrides** `glBindAttribLocation`.
So the engine's index table is not an internal choice — it is a public compatibility contract.

Reference measurements (all `verified 2026-11-15`, OptiFine 1.12.2 G5/G6_pre1 bytecode via `javap`,
pack scan of `Shaders_examples`, run log):

| Version | `mc_Entity` | `mc_midTexCoord` | `at_tangent` | Source |
| --- | --- | --- | --- | --- |
| ≤1.14, **incl. 1.12.2 (OptiFine)** | **10** | **11** | **12** | `net.optifine.shaders.Shaders.<clinit>`: `entityAttrib=10`, `midTexCoordAttrib=11`, `tangentAttrib=12`; bound per program via `glBindAttribLocationARB` only when the pack declares the attribute (`createVertShader` scans with `ShaderLine.isAttribute`) |
| 1.15/1.16 (OptiFine/Iris) | 11 | 12 | 13 | port `ProgramCreator:24-27` (copied from Iris 1.16.5) — matches Sundial’s `#if MC_VERSION >= 11500` branch |
| ≥1.17 (Iris) | no explicit location; engine binds | same | same | Sundial’s `#if MC_VERSION >= 11700` branch: plain `in vec4 mc_Entity;` |

OptiFine’s vertex data for the same attributes (`SVertexBuilder.drawArrays`, stride 56):
`mc_Entity` = **3 GL_SHORT** at offset 48 → `(blockId, renderType, metadata)`;
`mc_midTexCoord` = 2 GL_FLOAT at 32; `at_tangent` = 4 GL_SHORT at 40.
OptiFine has **no `at_midBlock`** (bytecode string scan: absent) — that is an Iris extension.

| ID | Size | Packs affected | Symptom without it | Task | Acceptance |
| --- | --- | --- | --- | --- | --- |
| A-01 | S (constants + audit) | Sundial (broken today); hardening for all | Sundial declares `layout(location = 10) in vec4 mc_Entity;` etc. (`programs/gbuffers/{Shadow,Terrain,Textured,Water}.vert`, `#else` branch = MC ≤1.14) the driver honours it over our binds, and the chunk VAO feeds indices **8/7** — so the shader reads disabled arrays = constant `(0,0,0,1)`. Measured: `[ATLAS BIND] prog=23 → ent=10 mid=11`; Sundial is the only pack with `[SHADOWGRID] nothing=21`. BSL/Complementary do not hardcode and are unaffected | 1) `IrisChunkShaderBindingPoints`: `TANGENT 6→12`, `MID_TEX_COORD 7→11`, `BLOCK_ID 8→10`, `MID_BLOCK 9→13`. Keep engine-injected `POSITION..MODEL_OFFSET` (0..4) and `NORMAL` (5); packs never name those. 2) Same numbers on the vanilla path: `ProgramCreator:24-27` and `DeferredWorldRenderingPipeline:809-812` → `10/11/12/13`. Both paths must share one convention; nothing else may hardcode these integers (audit with grep for `new ShaderBindingPoint(` / `bindAttributeLocation`). 3) Post-link audit in `IrisChunkProgramOverrides.createShader` after `build(...)` and in `ProgramCreator`: for each known name call `glGetAttribLocation` and log `[ATTR AUDIT] pass=… name=… want=… got=…` **on mismatch only**, once per (pass, name). Warn, do not fail: a mismatched pack still renders, just with a broken attribute — blanking the world is worse. Do **not** switch to “query locations and build the VAO per program”: `MultidrawChunkRenderBackend.createRegionTessellation` creates one tessellation per region, shared by all programs; per-program VAOs would multiply draw setup for no gain | `[ATLAS BIND]` shows `ent=10 mid=11` for every pack including Sundial; zero `[ATTR AUDIT]` mismatch lines; Sundial `[SHADOWGRID] nothing` falls from 21; BSL/Complementary unchanged. Reserve 6..9 and 14+ for pack-declared attributes the engine does not own |
| A-02 | S | every pack that gates on `mc_Entity.x` (waving foliage, water ID, sand) | Port’s `BlockContextHolder.set` uses `blockStateIds.getOrDefault(state, -1)`, and `BlockMaterialMapping.createBlockStateIdMap` inserts **only** `block.properties` entries. OptiFine (`SVertexBuilder.pushEntity` → `BlockAliases.getBlockAliasId(blockId, meta)` → `if (alias >= 0) blockId = alias`) **falls back to the raw numeric block id** (`Block.getIdFromBlock`) for every unaliased state. So on OptiFine `mc_Entity.x` is 0..255 for ordinary blocks; on our port it is `-1`, which packs read as “no material” and disable the effect. Inherited from Iris 1.16.5, wrong for the 1.12.2 target | In `BlockContextHolder.set`: `int mapped = blockStateIds.getOrDefault(state, -1); this.blockId = (short) (mapped >= 0 ? mapped : Block.getIdFromBlock(state.getBlock()));`. Keep `putIfAbsent` semantics in the map builder untouched. `mc_Entity.z` (metadata, OptiFine’s 3rd short) is **not** implemented: no pack in the set reads `mc_Entity.z/.w` (scan: zero hits); keep as a documented gap, do not grow the vertex format for it | `[MATID]` probe prints a real id (e.g. grass = 2) for unmapped blocks; BSL’s `block.properties` ids still win where declared; one in-client run on BSL + Complementary to confirm no waving regression. Extending `BLOCK_ID` from 2 to 3 shorts is a stride change — only if a pack that needs metadata ever appears |

Order: **A-01 before A-02.** A-01 is a constants change with a probe that proves itself in one run;
A-02 changes values every pack sees and needs a visual cross-check.

---

## Relictium-side tasks — need the other project open (2026-11-16)

These cannot be done in `Oculus-1.12_`: the code lives in `I:\MINECRAFT_MODS\Relictium`.

| ID | Size | Affects | Symptom / current state | Task | Acceptance |
| --- | --- | --- | --- | --- | --- |
| R-10 | L | every pack that reads `mc_Entity`, `mc_midTexCoord`, `at_tangent`, `at_midBlock` (BSL, Complementary, Sildur's, Mellow, Sundial, Solas, …) | **verified 2026-11-16:** the chunk vertex format carries no OptiFine attributes. **Полный план работ — `I:\MINECRAFT_MODS\Relictium\docs\plan-2026-11-16-chunk-vertex-attributes.md`.** `ChunkMeshAttribute` = POSITION, COLOR, TEXTURE, LIGHT, NORMAL, TANGENT; `MultidrawChunkRenderBackend.createRegionTessellation` (`:188-204`) binds only POSITION/COLOR/TEX_COORD/LIGHT_COORD from the vertex buffer plus MODEL_OFFSET from the UBO. Iris binds `mc_Entity`→8 and `mc_midTexCoord`→7 (`IrisChunkShaderBindingPoints`), so both read the disabled-array constant `(0,0,0,1)`; `blockID = int(mc_Entity.x / 100)` is 0 in every chunk shader, which is why grass does not wave and water/lava lose their material. Same data in the shadow program | Port the modern Iris shape (`XHFPModelVertexType`, stride 40): `MID_TEX_COORD@20` u16×2, `TANGENT@24` i8×4, `NORMAL@28` i8×3, `BLOCK_ID@32` i16×2, `MID_BLOCK@36` u8×4; extend `ChunkMeshAttribute`; mesher writes mid-tex (sprite min/max midpoint) and block id (from `BlockContextHolder`, A-02 fallback); bind the new attributes in **both** backends' tessellation (`MultidrawChunkRenderBackend`, `ChunkOneshotGraphicsState`); scale `mc_midTexCoord` by the same `textureScale` as `gl_MultiTexCoord0` in the shader transform (modern `SodiumTransformer:169-216` handles this via `iris_MidTex`) | `[ATLAS BIND]` reports enabled VAO arrays including the new slots; grass/leaves wave in the gbuffer; water/lava materials correct; Sundial `mc_midTexCoord` non-zero; BSL/Complementary no regression |

---

## Done — implemented and statically verified in this tree (2026-11-10)

| ID | What | Evidence |
| --- | --- | --- |
| D-01 | `#include` graph, recursive resolution, JCPP preprocessor, `#version` hoisting | `ShaderPack.java:128-143,212-228`; `shaderpack/include/*`; `JcppProcessor`, `GlslCollectingListener` |
| D-02 | `DRAWBUFFERS` digit-strings incl. concatenated `146`/`189`; `RENDERTARGETS` comma decimals; **last** occurrence wins | `ProgramDirectives.java:48-60,116-131`; `CommentDirectiveParser.java:31-32`; Aurora statically checked |
| D-03 | Program arrays 0..98 (`prepare`, `deferred`, `composite`, `shadowcomp`) | `ProgramSet.java:178-190` |
| D-04 | Compute arrays `<name>`, `<name>_a`…`<name>_z` | `ProgramSet.java:192-209` |
| D-05 | Fallback map: Hand→TexturedLit→Textured, Terrain→TexturedLit, EntitiesTrans/Glowing exist | `ProgramId.java`; Sildur's hand fallback already confirmed in logs |
| D-06 | `colortex<n>MipmapEnabled` + legacy buffer names | `ProgramDirectives.java:80-105` |
| D-07 | `size.buffer.<buffer>=<x> <y>` (float = relative, int = absolute) | `ShaderProperties.java:152-161`; `TextureScaleOverride`; `PackDirectives.java:235-259` |
| D-08 | `scale.<pass>` viewport scale | `ShaderProperties.java:139-150` |
| D-09 | `flip.<pass>.<buffer>` | `ShaderProperties.java:283-288` |
| D-10 | `program.<dim>/<id>.enabled=<expr>` incl. `&&`, `\|\|`, `!` | `ShaderProperties.java:257-259`; `ShaderPack.java:184-196` (`iris$evaluateCondition`) |
| D-11 | `texture.<stage>.<sampler>` for PNG / `ns:path` / `minecraft:dynamic/lightmap_1` | `ShaderProperties.java:261-281`; `CustomTextureManager` |
| D-12 | Stage toggles: `particles.before.deferred`, `prepareBeforeShadow`, `separateAo`, `oldLighting`, `sun/moon/clouds/vignette`, `blend.*`, `alphaTest.*` | `ShaderProperties.java:98-134,163-256` |
| D-13 | Feature flags: exactly 5 (`SEPARATE_HARDWARE_SAMPLERS`, `PER_BUFFER_BLENDING`, `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT`, `UNKNOWN`); unknown **required** → pack refused with error screen | `FeatureFlags.java:11-16`; matched the 1.16.5 tree when it still existed (2026-11-10) |
| D-14 | Colortex formats incl. `RGB16_SNORM`, `RGBA32UI`, `RGB10_A2`, `R11F_G11F_B10F`; unsupported → warn+ignore | `InternalTextureFormat.java:35,76,80,81` |
| D-15 | Compute execution in prepare / deferred / composite arrays | `CompositeRenderer.java:75-87,199-205,301-336` |
| D-16 | Image binding path (auto-detected image uniforms, render-target images, `layered=false` fix) | `ProgramImages`, `ImageBinding`, `samplers/IrisImages` |
| D-17 | `shadow.csh` compute dispatch before shadow pass | `DeferredWorldRenderingPipeline.java:292,926-930` |
| D-18 | Pack list sorting ignores `§` chat-formatting prefix | `ShaderpackDirectoryManager.java:83` |

---

## In progress

| ID | What | State | Next |
| --- | --- | --- | --- |
| P-01 | Unbound `gbuffers_hand` RGB becomes NaN inside its own shading path; final composite samples the alt buffer and shows black | `unverified` fix; root cause localised; `[HAND-PRE]`/`[HAND]`/`[HANDUNI]`/`[HANDFINAL]` probes added and deployed 2026-11-11, not yet exercised in-client | user run → `log-probe`; if uniforms finite, diff patched `gbuffers_hand` per pack |
| P-02 | 16-pack static audit | analysis complete, this file is the consolidation | delete `docs/tmp_shader_audit.*` after the backlog below is accepted |
| P-03 | Hand transparency in Unbound/Complementary and Sildur's (Reimagined solid): candidate is composite reading `depthtex1`/`depthtex0` where the hand must be, so depth-based fog/volumetrics composite over it | `implemented` 2026-11-04 (`copyPostHandDepth`), in-client `unverified`; references draw solid hand **before** translucents, 1.12.2 after, so the port must refresh `depthtex1` after the hand | `[DEPTH] pre-composite`: `noTrans.hand ≈ main.hand ≈ 0.5537` ⇒ depth is not the cause, inspect pack-specific composite path; still 0.88–0.99 ⇒ copy not executing / wrong buffer |

---

## Backlog — ordered smallest/simplest first

Size: **S** ≤ 1 file / low risk · **M** = parser + one renderer path · **L** = new GL subsystem.

| ID | Size | Packs affected | Symptom without it | Task | Acceptance |
| --- | --- | --- | --- | --- | --- |
| B-01 | S | none today | `RENDERTARGETS` with `" 1"` tokens would throw `NumberFormatException` | `parseDigitList`: `trim()` each token; filter empty | unit-style check; no pack changes |
| B-02 | S | none today | `DRAWBUFFERS` with spaces yields buffer `-1` | `parseDigits`: ignore non-digits after trim, log once if empty | same |
| B-03 | S | Complementary (VERYHIGH/ULTRA), Photon, Bliss | coloured-lighting floodfill never runs (`shadowcomp.csh` parsed, never dispatched); `getShadowCompCompute()` has **no call site**. Modern Iris **does** dispatch it (`IrisRenderingPipeline.java:461-462` → `shadows/ShadowCompositeRenderer.java:58`); only 1.16.5 lacked it, so this is a real modern-parity gap, not an inherited TODO | dispatch `getShadowCompCompute()` before shadow pass, same place as `shadowComputes` | `[SHADOWCOMP]` log: N programs dispatched when `COLORED_LIGHTING>0`; no GL 1286 |
| B-04 | M | Complementary, Noble, Bliss, RenderPearl | `image.<name> = ...` directives in `shaders.properties` are not parsed at all; `voxel_img`/`floodfill_img*` never created/bound. Modern Iris parses them at `ShaderProperties.java:514-570` into `ImageInformation` (limit 16) and gates on `FeatureFlags.CUSTOM_IMAGES` (`ShaderPack.java:220`); the port has `IrisImages`/`CustomImage` but no parser. RenderPearl declares `image.edge=edgeS rg rg8 unsigned_byte true true 1.0 1.0` and `image.blendWeight=blendWeightS rgba rgba8 unsigned_byte true true 1.0 1.0`, read by `composite{,1,2,3}.csh` and `deferred.csh` | parse `image.*` (name + 9-token spec) into custom image data; create textures; bind by uniform name in compute programs | Unbound ULTRA: images created at declared sizes/formats, `glGetError()==0` |
| B-05 | M | Mellow, Sundial, Photon | raw `TEXTURE_1D/2D/3D` `.bin` custom textures rejected (`ShaderProperties` multi-part value rejected; `ShaderPack.readTexture` TODO; `CustomTextureData.RawData*` never instantiated) | implement raw texture specs + upload path | Mellow `gaux3` worley 64³ R8 loads; Sundial RGB16 2D loads; no "more parts" warning |
| B-06 | M | Bliss, Noble, Photon | `gbuffers_block_translucent` (and `gbuffers_particles*` in Photon) has no `ProgramId`, so translucent blocks/particles fall back to another gbuffer program | add modern program IDs + route 1.12.2 translucent block/particle draws to them | Bliss `TRANSLUCENT_ENTITIES` path renders; program listed in startup dump |
| B-07 | L | Noble, Reverie, Bliss, RenderPearl | SSBO blocks not implemented; Noble/Reverie voxel paths cannot work. RenderPearl's whole light list is SSBO: `buf/auto_exp.glsl`, `hl.glsl`, `hlq.glsl`, `ll.glsl`, `llq.glsl` declare `layout(std430, binding = 0..4)`, sizes come from `bufferObject.0..4` in `shaders.properties:171-253` (inside `#ifdef BUFFER_16_8`), and the port parses neither `bufferObject.*` nor `buffer.*` | implement shader storage buffers: parse `bufferObject.<n>`/`buffer.<n>` + `relative`, create `ShaderStorageBufferHolder`, bind by index before compute dispatch and draws | Noble/Bliss load and voxel path runs without missing-buffer errors; RenderPearl light list binds 5 buffers with `glGetError()==0` |
| B-08 | L | Noble, Photon | 16-bit storage / subgroup extensions not declared or advertised | add `#extension` support check + `GL_NV_gpu_shader5`/`GL_KHR_shader_subgroup_*` capability advertising | extension-dependent shaders compile on a capable driver |
| B-09 | S **after A-01** | Reverie (refused), RenderPearl (refused), Shrimple (refused) | Measured 2026-11-15 — the three packs’ `iris.features.required`: RenderPearl `BLOCK_EMISSION_ATTRIBUTE COMPUTE_SHADERS CUSTOM_IMAGES ENTITY_TRANSLUCENT PER_BUFFER_BLENDING SEPARATE_HARDWARE_SAMPLERS SSBO`; Shrimple `COMPUTE_SHADERS CUSTOM_IMAGES`; Reverie `SSBO CUSTOM_IMAGES SEPARATE_HARDWARE_SAMPLERS HIGHER_SHADOWCOLOR`. Everything outside the port’s 5 flags maps to `UNKNOWN` → `FeatureMissingErrorScreen`. Much of it is **already physically implemented** and only undeclared: compute (`ComputeProgram`, `IrisRenderSystem.supportsCompute` returns true), image load/store (`IrisRenderSystem.bindImageTexture`, GL42→EXT fallback), buffer blending (`supportsBufferBlending`). Remaining work per flag: `CUSTOM_IMAGES` → gate exists, parser missing (**B-04**); `SSBO` → **B-07**; `HIGHER_SHADOWCOLOR` → small: 8 shadow color buffers instead of 2 (`ShadowRenderTargets.java:47` builds from `getColorSamplingSettings().size()`; modern `PackShadowDirectives.MAX_SHADOW_COLOR_BUFFERS_IRIS=8` vs `_OF=2`, selected by `pipeline.hasFeature(HIGHER_SHADOWCOLOR)`); `BLOCK_EMISSION_ATTRIBUTE` → **B-11**; `TESSELLATION_SHADERS` + `REVERSED_CULLING` (both only ever *optional* in our packs) → add with hardware checks `GL_ARB_tessellation_shader \|\| OpenGL40` and R-02’s reversed frustum; do not claim a flag before its feature lands | matching `FeatureFlags` for modern-Oculus set (`features/FeatureFlags.java` in reference has all 11 with hardware gates); Reverie loads; no error screen. Follow modern `ShaderPack.java:167-221`: valid **optional** flags also become `#define IRIS_FEATURE_<FLAG>` env defines — packs gate code on `#ifdef IRIS_FEATURE_SSBO` |
| B-10 | M | Complementary (VERYHIGH/ULTRA), Bliss | `image3D` / custom image uniforms are absent even though `ProgramImages` exists; shadowcomp compute expects them | part of B-04 + B-03; verify `image3D` binding (not only render-target 2D) | floodfill produces non-zero output; no 1286 |
| B-11 | M | RenderPearl (also any pack reading `at_midBlock`) | `BLOCK_EMISSION_ATTRIBUTE` is an unknown flag (→ B-09), and the attribute’s 4th component is never populated. Reference implementation measured 2026-11-15 (`Oculus/src/sodiumCompatibility/.../terrain_xhfp/XHFPTerrainVertex.java:84`): `memPutByte(ptr + 39, contextHolder.lightValue)` — the last byte of the 40-byte vertex, i.e. `at_midBlock.w`, fed from `BlockState.getLightEmission()` at the rebuild site (`MixinChunkRenderRebuildTask.java:52,60,82,96`) through `ChunkBuildBuffersExt.iris$setMaterialId(state, renderType, byte lightValue)` → `BlockContextHolder.lightValue` | Port layout fits with **no stride change**: `XHFPModelVertexType` (44-byte stride) declares `MID_BLOCK` as **3 BYTE at offset 40** — byte **43 is free**. 1) widen the element to 4 BYTE at 40; 2) write `lightValue` at 43 in both writers (`XHFPModelVertexBufferWriter{Nio,Unsafe}`); 3) extend `ChunkBuildBuffersExt.iris$setMaterialId` + `BlockContextHolder.set` with the byte; 4) populate from `IBlockState.getLightEmission()` in `MixinChunkRenderRebuildTask` (verify the 1.12.2 getter exists via `mc-source`); 5) declare the flag only after 1–4. Packs declare `in vec4 at_midBlock` themselves; after A-01 they read it from binding 13 — check RenderPearl’s `prog/lit.vsh` declaration for a hardcoded `layout(location=)` (it is in the GLSL-4.40 `component=` generation, see out-of-scope note) | `at_midBlock.w` non-zero on light-emitting blocks (probe readback or a pack effect that uses it); format change does not regress BSL/Complementary (they never declare `at_midBlock`) |

---

## Out of scope for 1.12.2 (no equivalent subsystem)

| Item | Why |
| --- | --- |
| `dh_terrain` / `dh_water` (Distant Horizons) | DH does not exist on 1.12.2; programs are absent from `ProgramId` and are ignored |
| `voxy_*` programs | Voxy is not a 1.12.2 mod |
| `setup` program stage | not present in Oculus 1.16.5 either; modern-only |
| `begin`/`end` program stages | not present in Oculus 1.16.5; Mellow's `begin.csh` is a modern-only compute stage |
| `gbuffers_particles_translucent` | only if a pack ships it; Photon ships `gbuffers_particles` — covered by B-06 |
| Core-profile (GL 3.3+ core) context | not a port goal — see “Why not GL3/GL4 core” below |

### Why not GL3/GL4 core — answered 2026-11-15

The port already runs on a driver-reported **4.6 compatibility** context and already calls GL 4.2/4.3
functions (`glBindImageTexture`, `glDispatchCompute`, `glBlendFuncSeparatei`, multidraw-indirect via
`GL_DRAW_INDIRECT_BUFFER`). Every feature the missing packs need — SSBOs (4.3), image specs, 8 shadow
color buffers — is implementable on the current compat context; **no context change is required**.

A *core* profile is a different proposition and was ruled out:

- Vanilla 1.12.2 fixed-function rendering — matrix stack, `glBegin`/display lists, `TexEnvi`,
  light/fog, fixed-function vertex arrays, and every mod’s `Tessellator` draw — does not exist in
  core. Relictium replaces chunk rendering only; entities, tile entities, GUI, font, particles and
  all mod rendering would have to be reimplemented = rewriting Minecraft, not the mod.
- The packs themselves do not compile on core: every shader here is `#version … compatibility` and
  reads `gl_ModelViewMatrix`, `gl_TextureMatrix`, `gl_Color` from day one. A perfect engine on a
  core profile would fail 100% of packs.

Conclusion: stay on compat, add the missing *engine features* (B-04/B-07/B-09/B-11, A-01/A-02).

---

## Per-pack prediction from the static audit (no launch needed)

| Pack | Expected now | Blocking cards |
| --- | --- | --- |
| Complementary Unbound r5.2.2 | loads; default profiles render; **hand NaN** P-01; colour-lighting compute never runs | P-01, B-03, B-04 |
| Complementary Reimagined r5.5.1 | loads; hand finite (control); same shadowcomp gap at high profiles | B-03, B-04 |
| BSL v8.4.01 | loads; expected mostly correct (lineage matches port); `program.enabled` expressions implemented | none known |
| Pastel v1.200 | same lineage as BSL; expected mostly correct | none known |
| Sildur's Enhanced Default | loads; only `gbuffers_textured` + sky/clouds; hand uses fallback (verified in logs) | none known |
| Sildur's Vibrant Extreme | loads; no entities/hand programs; formats supported | none known |
| Sildur's Fabulous (folder) | **resource pack, not a shader pack** — ignore | — |
| §lE-LITE 5.1.3 | loads (sorting strips `§`); risk: `GL_EXT_gpu_shader4`/`GL_ARB_gpu_shader5`, `RGB10_A2`, `R8` | B-08 (verify) |
| superDuperVanilla | loads; `RGB16_SNORM` supported; 40 `RENDERTARGETS` files | none known |
| Aurora Fantasy 5.6 | loads; `DRAWBUFFERS:146/189` parsed; `texture.deferred.colortex*` supported; `particles.before.deferred` implemented | none known |
| Bliss v2.1.2 | loads (all flags optional); **partial**: `gbuffers_block_translucent` ignored, shadowcomp compute ignored, SSBO path absent, images partial | B-03, B-04, B-06, B-07 |
| Noble v1.9.9 | loads; **broken voxel/coloured-light path** (SSBO + `RGBA32UI` + 16-bit storage + compute) | B-07, B-08, B-09 |
| Reverie v1.0 | **refused at load** (unknown required flags) | B-09 (HIGHER_SHADOWCOLOR part is S once A-01 ordering is respected; full parity needs B-04/B-07) |
| Photon v1.4 | loads; **partial**: `setup.csh` ignored (modern-only), shadowcomp ignored, raw 3D textures unsupported, `gbuffers_particles` ignored | B-03, B-05, B-06 |
| Mellow v3.5 | loads; `size.buffer.*` and `program.*.enabled` work; `gaux3` `.bin` cube and custom LUT stage partially missing | B-05 |
| Sundial Lite v1.2.0 | loads; `clrwl_*` compute names ignored; `RGB16` `.bin` custom texture missing; **shadow map empty (`nothing=21`)** because its `layout(location=10/11)` overrides our binds (A-01) | **A-01** (then B-05, and compute-name mapping, unsized) |
| Shrimple v0.12 | **refused at load** — `iris.features.required=COMPUTE_SHADERS CUSTOM_IMAGES`, the latter unknown | B-09 (needs B-04) |
| RenderPearl v2.8.0-beta.4 | **refused at load** — 7 required flags incl. `SSBO`, `CUSTOM_IMAGES`, `BLOCK_EMISSION_ATTRIBUTE`; even past the gate its GLSL 4.40 `layout(location=…, component=…)` vertex layout is unachievable on 1.12.2 | B-09/B-07/B-11 for the gate; the `component=` generation stays out of scope |

---

## Next three cards to execute (smallest first)

1. **A-01** — attribute indices to OptiFine-1.12.2 numbers + post-link `[ATTR AUDIT]` (S; fixes Sundial’s empty shadow map, hardens every pack, no pack regression risk since non-hardcoding packs follow engine binds).
2. **A-02** — `mc_Entity.x` fallback to `Block.getIdFromBlock` (S; one-line behavioural parity fix with OptiFine, needs a visual cross-check on BSL/Complementary).
3. **B-01 / B-02** — defensive directive parsing (S, unchanged).

Then the existing B-03/B-04 chain and B-09 (feature flags) once its dependencies land. A-01 must
precede B-11: B-11’s acceptance depends on `at_midBlock` sitting at its final index 13.
