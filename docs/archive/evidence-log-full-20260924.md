# Evidence Log

Хронологический журнал подтверждённых находок и убитых гипотез. Только факты с
источником. Статус-слова: implemented / partially implemented / parsed only /
compiled only / unverified / verified <дата> / DEAD <что опровергнуто>.

## 2026-08-23 — Атрибуты gbuffer-программы (DEAD)

Гипотеза «gbuffer program's vertex attributes aren't bound → degenerate
terrain» — **DEAD**. `IrisChunkProgramOverrides.createShader` (135-144) биндит
iris_Pos→POSITION, iris_Color→COLOR, iris_TexCoord→TEX_COORD,
iris_LightCoord→LIGHT_COORD, iris_Normal→NORMAL, at_tangent→TANGENT,
mc_midTexCoord→MID_TEX_COORD, mc_Entity→BLOCK_ID, at_midBlock→MID_BLOCK,
iris_ModelOffset→MODEL_OFFSET. Sodium-шейдер 105_gbuffers_terrain_sodium.vsh
объявляет iris_* (6-13). `getTerrainVertexShaderSource` возвращает sodium-шейдер.

## 2026-08-23 — matchPass / beginPass (implemented, compiled only)

- `matchPass` (DeferredWorldRenderingPipeline.java:590): убран гейт
  `!isMainBound` — теперь `if (!isRenderingWorld || isRenderingFullScreenPass ||
  isPostChain) return;`.
- `beginPass` (608): `isMainBound = (pass != null)` (622) вместо `= true`.
- `end(pass)` (1471): `current.stopUsing(); current = null; Program.unbind();`.
- Состояние: `compiled only`, не проверено в клиенте на предмет terrain.

## 2026-08-23 — Пробы (instrumentation)

- [IrisEndPass] печатает GL_DRAW_FRAMEBUFFER_BINDING + GL_CURRENT_PROGRAM в
  конце terrain-прохода. progBeforeUnbind=16/19 (gbuffer SOLID/TRANSLUCENT)
  current=true → gbuffer-программа привязана во время draw.
- [IrisRBLret] печатает avg/rng блоков terrain и sky в gbuffer → terrain-зона
  равномерна (тогда казалось, что terrain-фрагменты не ложатся).
- [TERRAIN PROG] печатает программу в начале terrain-прохода: SOLID/CUTOUT/
  CUTOUT_MIPPED→handle 16, TRANSLUCENT→handle 19.
- [IrisGbufPix] gbuffer center rgba — см. 2026-08-24 (чёрный).
- [IrisMainPix] main framebuffer center — не ноль (цвета неба/террана).

## 2026-08-24 — VAO / vertex format (candidate B RULED OUT)

Субагент search-01: VAO per-region-tessellation биндит POSITION0/COLOR1/
TEX_COORD2/LIGHT_COORD3 из VBO + MODEL_OFFSET4 (per-instance). Порт добавляет
через XHFPModelVertexType (stride 44) MID_TEX_COORD20/TANGENT28/NORMAL32/
BLOCK_ID36/MID_BLOCK40 (MixinMultidrawChunkRenderBackend.iris$addAdditionalBindings
32-45). Все 10 точек (0-9) несут данные; VAO общая. → **candidate B RULED OUT.**

## 2026-08-24 — FBO во время draw (candidate A RULED OUT)

Субагент: gbuffer привязан в beginPass через pass.use() (625) и НЕ ребиндится
до MultidrawChunkRenderBackend.render() (371). Геометрия выпускается
(multiDrawArraysIndirect, data-dependent). Проба читает тот же gbuffer-FBO.
→ **candidate A RULED OUT.**

## 2026-08-24 — [ATLAS BIND] лог: C1 RULED OUT, terrain пишет ЧЁРНЫЙ

Лог latest.log (play session, ComplementaryUnbound):
- prog=16 (SOLID/CUTOUT_MIPPED/CUTOUT) `sampler=tex unit=0 boundOnUnit=10
  atlasId=10 match=true` → atlas привязан к unit 0, `tex` читает atlas.
  `depthTest=true depthWrite=1`; `attribs(pos/col/tex/nrm/moff/ent/mid)=
  0/1/2/5/4/8/7` (совпадает с binding points); geometry issued (cmdCpu0
  реальные команды: 344/1/8360/5). → **C1 RULED OUT** (terrain не discarded
  из-за пустого tex; terrain рисуется, depth пишется, atlas корректен).
- [IrisGbufPix] gbuffer center `rgba=0,0,0,255` (6/7 кадров; 1 кадр оранжевый
  249,101,22) → terrain пишет **ЧЁРНЫЙ** цвет в gbuffer. Корень смещён:
  lighting/texture-unit samplers не привязаны → lighting=0 → чёрный terrain.
- Shadow bug (user, визуально): mob shadow показывает entity texture atlas с
  неверным UV (x3/x4) → texture-unit conflict: shadow/lightmap samplers
  дефолтят на unit 0 (atlas) вместо своих текстур. Тот же класс корня, что
  чёрный terrain.
- `errBefore=1282` (GL_INVALID_OPERATION) предшествует каждому terrain draw;
  `err=0` после. Предсуществующая GL-ошибка, не от самого draw.
- prog=19 (TRANSLUCENT) `depthWrite=0` (корректно).

## 2026-08-24 — Новая гипотеза C3: lighting/texture-unit samplers не привязаны

Terrain geometry/atlas/depth корректны, но цвет чёрный. Lighting samplers
(lightmap, shadowtex0/1, normals, speculars) для gbuffer terrain program,
видимо, не привязаны к своим unit-ам → дефолт на unit 0 (atlas) → lighting=0
(читает atlas.g/b=0) → чёрный terrain. Shadow bug = тот же механизм (shadow
sampler на unit 0 = atlas). Проверить createTerrainSamplers
(DeferredWorldRenderingPipeline.java:360-374): регистрирует ли он lightmap/
shadow/gbuffer samplers, или только albedo (addLevelSamplers → tex/texture/
gtexture). Фикс: добавить привязку lightmap→unit1, shadow→shadow-units,
gbuffer samplers для terrain program.

## 2026-08-24 — ROOT CAUSE: shadow pass no-op → empty shadow depth → black terrain

Субагент iris-ref (чтение форка, без пробы): `ShadowRenderer.renderShadows`
пустой (no-op); `MixinLevelRenderer.iris$renderTerrainShadows` явно скипает
("Shadow pass NOT IMPLEMENTED in 1.12.2 port"). Shadow depth texture СОЗДАЁТСЯ
и БИНДИТСЯ к samplers (addShadowSamplers dynamic, гейт hasShadowSamplers=true,
т.к. fsh объявляет sampler2DShadow shadowtex0/1 и сэмплит через shadow2D), но
НИКОГДА не рендерится внутрь → содержимое 0/undefined. С sampler2DShadow +
COMPARE_REF_TO_TEXTURE(LESS): ref<=0 false → возвращает 0.0 → 100% в тени →
ЧЁРНЫЙ terrain. Т.е. samplers привязаны, но к ПУСТОЙ depth texture.

ФИКС (interim, deployed 2026-08-24, bak-20260824-2028→current): в
`ShadowRenderer.renderShadows` вызывается `targets.clearDepthToLit()`
(ShadowRenderTargets.java): биндит depthSourceFb + noTranslucentsDestFb и
glClear(GL_DEPTH_BUFFER_BIT) с glClearDepth(1.0) → shadow depth = far = "fully
lit" → terrain НЕ в тени → видимый (без реальных теней). Реальные тени
требуют реализации shadow pass (render scene depth из light POV) — отдельная
большая задача.

Статус: compiled only (не проверено в клиенте, ждём play).

## Убитые гипотезы

- "gbuffer program's vertex attributes aren't bound → degenerate terrain" — DEAD (2026-08-23).
- Candidate B (VAO/vertex-format mismatch) — RULED OUT (2026-08-24, search-01).
- Candidate A (gbuffer FBO not bound during draw) — RULED OUT (2026-08-24).
- Candidate C1 (terrain discarded because `tex` reads empty → alpha 0) — RULED OUT (2026-08-24, [ATLAS BIND] match=true, terrain writes black not discarded).
- Candidate C3 (terrain lighting/texture-unit samplers not bound → default to unit 0 atlas → lighting=0 → black) — RULED OUT (2026-08-24, iris-ref): createTerrainSamplers DOES register lightmap→unit1, shadowtex0/1→shadow units, normals, speculars; samplers ARE bound. Root cause is the empty shadow depth texture (see below), not unbound samplers.
- (older) неполный атлас / mc_midTexCoord вырожден / multidraw недоступен /
  Relictium-изменения как причина столбов — DEAD.

## Процесс сборки

- НЕ clean; `compileJava reobfJar --no-daemon`. Проверять refmap (~34160 байт).
- Деплой: только oculus-mc1.12.2-0.1.jar + relictium-1.2.0.jar. Бэкап
  `<имя>.bak-yyyyMMdd-HHmm`. Bash: Remove-Item/rm/del ЗАПРЕЩЕНЫ → Move-Item.
- LWJGL2: glGetInteger(GL_VIEWPORT,buf) нужен buf ≥16; glReadPixels direct
  ByteBuffer; GL_CURRENT_PROGRAM = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM).

## 2026-08-27 — ROOT CAUSE: terrain collapse = camera-relative vs world-space iris_ModelOffset

Сравнение форка (upstream Iris 1.16.5 = коммит 4d1d34f75; текущий порт =
6ad8d57c6). `IrisChunkProgram.java` идентичен между коммитами (читает
GL_MODELVIEW_MATRIX). Upstream 1.16.5 бейкает per-chunk WORLD-оффсет в
GL_MODELVIEW_MATRIX и оставляет iris_ModelOffset=0. Порт 1.12.2 использует
Relictium Sodium backend, который вместо этого питает iris_ModelOffset
CAMERA-RELATIVE per-chunk оффсетом (camera.getChunkModelOffset в
MultidrawChunkRenderBackend.setupDrawBatches:488-492; бинд через
IrisChunkProgramOverrides:144 iris_ModelOffset→MODEL_OFFSET, per-instance из
uniformBuffer, divisor true). `SodiumTerrainTransformer:56,63` инжектит
iris_ModelOffset и заменяет gl_Vertex на `(iris_Pos*u_ModelScale)+iris_ModelOffset.xyz`.

Шейдерпак (Complementary) в 105_gbuffers_terrain_sodium.vsh:452-454:
`position = gbufferModelViewInverse * iris_ModelViewMatrix * vec4(iris_Pos +
iris_ModelOffset.xyz,1.0); gl_Position = gl_ProjectionMatrix * gbufferModelView *
position;` — требует iris_ModelViewMatrix * (pos+offset) == gbufferModelView *
worldPos. С camera-relative offset (pos+offset == worldPos - cameraPos) и
iris_ModelViewMatrix == gbufferModelView получается ДВОЙНОЙ camera-translation →
terrain коллапсирует в одну точку у камеры (4-31% coverage, off-center, как в
логах [DEPTHCOV]/[READBACK]).

ФИКС (deployed 2026-08-27, bak-20260827-2021): IrisChunkProgram.setup() теперь
iris_ModelViewMatrix = gbufferModelView * T(cameraPos), cameraPos =
-translationColumn(gbufferModelView). JOML-поля package-private → извлекаем через
FloatBuffer (column-major indices 12/13/14). normalMatrix = inverse-transpose
(3x3 == R, корректно для нормалей). gbufferModelView захвачен в
MixinLevelRenderer.iris$renderTerrainShadows (setupTerrain INVOKE); renderSky
использует push/pop (RenderGlobal.renderSky:1365→1396, 1402→pop), так что modelview
восстановлен до camera modelview к setupTerrain → capture корректен (translation =
-cameraPos).

ТАКЖЕ: убран каждый-кадр glReadPixels в MixinRenderGlobal.iris$endTerrainLayer
(3 readPixels × 4 terrain layers/frame) — постоянный FPS-killer (60 vs 180).
Остаточные периодические (every 30 frames) [READBACK]/[DEPTHCOV]/[GLERR]/
[IrisGbufPix]/[IrisMainPix]/[TERRAIN FB] зонды в DeferredWorldRenderingPipeline
остаются — убрать после подтверждения в клиенте.

Статус: compiled only, НЕ проверено в клиенте (ждём play).

## Убитые гипотезы (дополнение 2026-08-27)

- "iris_ModelViewMatrix = gbufferModelView (из GL_MODELVIEW_MATRIX) достаточно для
  terrain" — DEAD/INSUFFICIENT: GL_MODELVIEW_MATRIX в Relictium = camera modelview,
  но iris_ModelOffset camera-relative → двойной camera-translation. Нужен
  iris_ModelViewMatrix = gbufferModelView * T(cameraPos).
- "FPS 60 vs 180 — от архитектуры рендера terrain" — RULED OUT: постоянный
  убийца = каждый-кадр glReadPixels в MixinRenderGlobal.iris$endTerrainLayer
  (удалён). Периодические зонды (every 30 frames) дают стуттер, не постоянный 60.

## 2026-08-28 — Кластер A: фикс active-texture-unit (deployed, unverified)

- Корень (подтверждён mc-source): ваниль `RenderItem.renderItem`,
  `RenderEntityItem.doRender`, `ParticleManager.renderParticles`, `Render.renderShadow`
  НЕ вызывают `setActiveTexture` — полагаются, что активный texture-unit = 0
  (только lightmap через enableLightmap/disableLightmap переключает на 1 и возвращает
  в 0). Порт `ProgramSamplers.update()` (src/.../gl/program/ProgramSamplers.java)
  восстанавливал сохранённый активный юнит после бинда самплеров; из-за отсутствия
  DSA (bind-then-operate оставляет юнит забинденным) сохранённый юнит мог быть ≠0 →
  утечка активного юнита → ванильный `bindTexture` ложился на юнит 1, а gbuffer-
  сэмплер `texture` (юнит 0) брал не ту текстуру → solid/белые квадраты (баги 1,5)
  и тень-атлас (баг 4).
- ФИКС (deployed 2026-08-28 19:42, bak-20260828-1942→active): `ProgramSamplers.update()`
  теперь форсирует `OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit)` (юнит 0)
  после бинда самплеров вместо восстановления сохранённого значения. Добавлена проба
  `[ATUNIT]` (логирует не-нулевой активный юнит, max 5 раз, глобальный throttle).
- Статус: `compiled only` → deployed, НЕ проверено в клиенте (ждём play + [ATUNIT]).

## 2026-08-28 — Кластер C: reload делает полный teardown (исследовано, гипотеза)

- `iris-ref` обнаружил: upstream reference tree УДАЛЁН (нет сравнения с 1.16.5).
  Чтение порт-source: `Iris.reload()` (Iris.java:503) → `destroyEverything()` →
  `PipelineManager.destroyPipeline()` (resetTextureState биндит 0 на юниты 0–7,
  активный → TEXTURE0) → `loadShaderpack()` + `preparePipeline()` (полное пересоздание,
  COUNTER/TIMER сброшены). `DeferredWorldRenderingPipeline` НЕТ `reload()` (только
  `destroy()` :777). ⇒ "reload не сбрасывает состояние" — НЕ отсутствие reset.
- Вероятные причины бага 6: (а) reload-клавиша = plain `KEY_R` (Iris.java:685), не
  F3+R → непредсказуемые перезагрузки при нажатии R; (б) исключение в recreate,
  ловится не везде → пайплайн уничтожен, но не пересоздан.
- Статус: `unverified` — нужна проверка в клиенте (ловится ли ошибка при reload;
  триггерится ли reload нажатием R).

## 2026-08-28 — Кластер C (reload): entity glow / player vanish = GL-state leak в entity-pass

- Симптом (пользователь, ПОСЛЕ reload шейдеров): некоторые мобы очень ярко светятся
  (половина экрана), тело игрока исчезает в F5 (3-е лицо).
- Корень (подтверждён mc-source): entity-рендер полагается на ДЕФОЛТНОЕ GL-состояние
  (active unit 0, full-res viewport, default FBO, depth on, cull on, blend OFF,
  depthFunc=515, alphaFunc=516/0.1) и НИКОГДА его не переустанавливает. Ванильные
  RenderManager/RenderItem/ParticleManager/Render.renderShadow не трогают эти состояния.
  Предыдущий pass (shadow/composite/terrain) может оставить НЕ-дефолтное состояние →
  утечка: half-res viewport → entity «половина экрана»; additive blend → «очень ярко»;
  неверный FBO → «исчезает».
- Ключевое наблюдение (чтение Pass.use()/matchPass): entity-рендер НЕ вызывает
  Pass.use() — matchPass вызывается только для terrain (через begin(BlockRenderPass):1523)
  и sky (1388), НЕ для entities. Значит entity НАСЛЕДУЕТ FBO/viewport/blend от terrain-pass.
  Terrain свой pass имеет blend-override (apply() в Pass.use:1606), поэтому terrain в
  порядке; entity-pass override НЕ имеет → Pass.use вызывает BlendModeOverride.restore()
  (1620), который ВОССТАНАВЛИВАЕТ утёкший включённый additive blend → мобы светятся.
  FBO/viewport корректны (Pass.use биндит gbuffer + full-res viewport), поэтому «половина
  экрана» — скорее additive blend (glow), чем viewport.
- ФИКС (deployed 2026-08-28 20:44, bak-20260828-2044→active): в GbufferPrograms.
  beginEntities() и beginBlockEntities() добавлен resetEntityGlState(), который ДО
  отрисовки entity принудительно ставит дефолт: disableBlend(), setActiveTexture(
  defaultTexUnit), enableDepth(), enableCull(), depthFunc(515), alphaFunc(516,0.1F).
  Поскольку entity-путь НЕ вызывает Pass.use(), reset НЕ перезаписывается restore().
  Сигнатуры подтверждены mc-source (GlStateManager.enableDepth/enableCull/disableBlend/
  depthFunc/alphaFunc; OpenGlHelper.setActiveTexture/defaultTexUnit=33984=GL_TEXTURE0;
  Framebuffer.bindFramebuffer). ВАЖНО: entities рендерятся в gbuffer GlFramebuffer, НЕ в
  default FBO — поэтому FBO НЕ ребиндим в reset (иначе сломали бы gbuffer-запись).
- Добавлена проба [ENT] (MixinRenderManager.iris$beginEntityRender): логирует activeUnit/
  viewport/blend/fbo при аномалии (intId<0 || activeUnit!=0 || blendOn), max 20, глобальный
  throttle. Подтвердит, какое состояние текло (и что фикс его убрал).
- Статус: compiled only → deployed, НЕ проверено в клиенте (ждём play + [ENT] + визуально).

## 2026-08-29 — Краш при загрузке (НЕ код порта)

- Симптом: игра падала сразу при загрузке мира на деплое Кластера A+C
  (bak-20260828-2044). Пользователь прислал hs_err_pid25032.log.
- Диагноз (чтение дампа): JVM native crash `EXCEPTION_ACCESS_VIOLATION
  (0xc0000005)` в `OpenAL64.dll+0x11066` → `alcCreateContext` (инициализация
  звука, Thread-5), НЕ в GL/шейдерном коде. Игра УСПЕШНО загрузила шейдерпак
  ComplementaryUnbound (лог 00:16:09) и только потом упала на init звука
  (00:16:10). ⇒ краш — окружение (OpenAL/аудио), НЕ наш код.
- Следствие: мой деплой Кластера A+C ОПРАВДАН — shadow-рендер отработал нормально,
  краш не связан с шейдерами. Не воскрешать гипотезу «сломал деплоем».

## 2026-08-29 — Shadow pass Phase A: entity + block-entity тени (compiled only → deployed)

- Корень (чтение порт-source): `ShadowRenderer.renderShadows` был STUB
  (только `clearDepthToLit()`). `ShadowRenderer.ACTIVE` НИКОГДА не выставлялся
  в true (только `HandRenderer.ACTIVE` переключается) ⇒
  `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` всегда false ⇒ все
  Sodium shadow-миксины (`MixinSodiumWorldRenderer` и др.) никогда не
  срабатывали. `MatrixUniforms` тем не менее ПОСТОЯННО поставлял `shadowProjection`
  (из `ShadowMatrices.createOrthoMatrix(distance)`) и `shadowModelView`
  (из `createShadowModelView`) во ВСЕ шейдеры ⇒ Sildurs, сэмплящий
  `shadowProjection` для on-screen entity, получал ortho-матрицу, но пустой
  shadow-depth ⇒ искажения (fish-eye / broken-bones).
- Реализация (ShadowRenderer.renderShadows, 2026-08-29, bak-20260829-1908→active):
  выставить `ACTIVE=true`; забиндить shadow-FBO (`targets.getDepthSourceFb()`);
  viewport (0,0,resolution,resolution); выставить `ShadowRenderer.PROJECTION`
  (Matrix4f из ortho float[]) и `MODELVIEW` (из createShadowModelView);
  `setupGlState(shadowProj)` (push+load ortho projection, disableCull) +
  push+load shadow modelview на GL_MODELVIEW; рендер entities через
  `RenderManager.renderEntityStatic(entity, tickDelta, false)` (renderPos=0 ⇒
  АБСОЛЮТНЫЕ мировые координаты, т.к. shadow-modelview уже несёт camera/light
  translation); рендер block-entities через 7-arg
  `TileEntityRendererDispatcher.instance.render(te, x,y,z, tickDelta, -1, 1.0F)`
  с абсолютным `blockpos`; restore (pop modelview, restoreProjectionMatrix,
  enableCull, ACTIVE=false, viewport+FBO restore).
- Ключевые технические находки (1.12.2 API, подтверждены mc-source):
  - Shadow modelview = LIGHT VIEW matrix (grid-snapped camera translation из
    `ShadowMatrices.createModelViewMatrix`). Entity/block-entity рендерятся в
    АБСОЛЮТНЫХ мировых координатах ⇒ `RenderManager.setRenderPosition(0,0,0)`
    (НЕ cameraPos — иначе двойной translation), и `TileEntityRendererDispatcher`
    через 7-arg `render` с абсолютным `blockpos`.
  - `TileEntityRendererDispatcher.render(TileEntity, float, int)` (3-arg) делает
    distance-check против `entityX/Y/Z` (задаются `prepare`, в shadow-pass НЕ
    вызывается) ⇒ далёкие TE отсекаются. Поэтому 7-arg `render(te,x,y,z,...,1.0F)`
    с абсолютными координатами (обходит distance-check).
  - `ShadowRenderer.PROJECTION` читается `ShadowRenderingState.getShadowOrthoMatrix()`
    (возвращает при ACTIVE) ⇒ обязан быть выставлен (Matrix4f.fromFloatBuffer).
  - `MixinSodiumWorldRenderer`: swap visibility graph + capture `visibleBlockEntities`
    только при `areShadowsCurrentlyBeingRendered()` true. Т.к. `ACTIVE` сбрасывается
    в false в конце `renderShadows` (до main-pass), main-pass НЕ затрагивается.
    `visibleBlockEntities` заполняется в `updateChunks` (main-pass, ACTIVE=false) ⇒
    пуст. Phase A рендерит block-entities напрямую (не через `visibleBlockEntities`).
  - `targets.clearDepthToLit()` биндит+клирит depth обоих shadow-FBO и
    ВОССТАНАВЛИВАЕТ предыдущий FBO ⇒ я бинжу `depthSourceFb` сам после него.
- Terrain shadows (Phase B) НЕ реализованы: `MixinLevelRenderer.iris$renderTerrainShadows`
  — no-op; 1.12.2 `RenderGlobal` не умеет рендерить в custom-FBO; потребует
  драйва `RenderGlobal.setupTerrain`/`renderBlockLayer` в shadow-FBO + гард
  capture-миксинов (чтобы `gbufferProjection` не перезаписался shadow-ortho).
  Отложено. Entity/block-entity тени достаточно, чтобы мобы отбрасывали тень на
  terrain (shadow-map содержит occluders; receiver тестируется шейдером).
- Статус: `compiled only` → deployed (reobfJar + checkstyle OK), НЕ проверено
  в клиенте. Ждём play (Complementary + Sildurs, reload обоих) для точек 1–4.

## 2026-08-29 — API-классы: modern Iris 1.21+ → 1.12.2 порт (маппинг)

| Modern Iris (1.21+) | 1.12.2 порт | Примечание |
|---|---|---|
| `LevelRenderState`/`LevelRenderer` | `RenderGlobal` + `SodiumWorldRenderer`(Relictium) | нет render-into-custom-FBO |
| `EntityRenderDispatcher.submit` | `RenderManager.renderEntityStatic(e, tickDelta, false)` | relative=pos-renderPosX; ставим renderPos=0 ⇒ абсолют |
| `BlockEntityRenderDispatcher.submit` | `TileEntityRendererDispatcher.render(te,x,y,z,tickDelta,-1,1.0F)` (7-arg) | 3-arg делает distance-check vs unset entityX/Y/Z |
| `sections.renderGroup` (Sodium terrain) | недоступно напрямую | Phase B через RenderGlobal |
| `LevelRendererExtension.sodium$setMatrices` | `ShadowRenderer.MODELVIEW`/`PROJECTION` + GL-стек | PROJECTION читается ShadowRenderingState |
| `setupProjectionMatrix`/`restoreProjectionMatrix` | `IrisRenderSystem.setupProjectionMatrix(float[])`/`restoreProjectionMatrix()` | есть в порту |
| `Frustum.prepare(x,y,z)` | `Frustum.setPosition(x,y,z)` | Phase A не нужен (нет frustum-cull entity) |
| `getSkyAngle(tickDelta)` | `world.getWorldTime()/24000f` (порт getSkyAngle) | уже в порту |

## 2026-08-29 (2) — ROOT CAUSE: shadow pass НИКОГДА НЕ ВЫЗЫВАЛСЯ (dead code)

- Симптом (пользователь, после деплоя Phase A bak-20260829-1908): Complementary — «всё как
  раньше» (тени не появились); Sildurs — «тень ломается и становится атласом» при взгляде
  на солнце под углом. Т.е. мой renderShadows не дал эффекта, а Sildurs-регрессия (атлас)
  шла от Кластера C в том же джаре, не от Phase A.
- Диагноз (grep `renderShadows` по src): метод ОБЪЯВЛЕН (интерфейс
  `WorldRenderingPipeline.renderShadows(ActiveRenderInfo)`, ShadowRenderer.java:399) и
  РЕАЛИЗОВАН (DeferredWorldRenderingPipeline.java:1157 → `shadowRenderer.renderShadows`
  :1169), НО НЕТ НИ ОДНОГО ВЫЗОВА `pipeline.renderShadows(...)` в порту. ⇒ весь Phase A
  `ShadowRenderer.renderShadows` — МЁРТВЫЙ КОД, никогда не исполнялся. Shadow-depth
  оставался в прежнем неопределённом состоянии (clearDepthToLit не вызывался) ⇒ Complementary
  «как раньше».
- Место, где вызов ДОЛЖЕН быть: `MixinLevelRenderer.iris$renderTerrainShadows`
  (INVOKE-хук на `RenderGlobal.setupTerrain`, живой — он же ре-захватывает gbufferProjection,
  и terrain рендерится корректно). Его тело содержало устаревший комментарий
  «Shadow pass NOT IMPLEMENTED in the 1.12.2 port», цитирующий upstream-сигнатуру
  `ShadowRenderer.renderShadows(LevelRenderer)` и NPE в `levelRenderer.getRenderBuffers()`.
  Наш портированный оверлоад `renderShadows(ActiveRenderInfo)` НЕ трогает LevelRenderer
  (использует `Minecraft.world` / `RenderManager` / `TileEntityRendererDispatcher`
  напрямую) ⇒ возражение устарело.
- Подтверждено (mc-source): `RenderGlobal.setupTerrain(Entity, double, ICamera, int, boolean)`
  — сигнатура хука совпадает ⇒ хук ОГНЕНЬ (firing). `Render.doRenderShadowAndFire`
  (Render.java:334) гейтит ванильный blob-shadow через `renderManager.isRenderShadow()` —
  мой `rm.setRenderShadow(false)` его подавляет (только крошечный fire-квадрат может
  записать чуть depth, пренебрежимо). `MatrixUniforms` (22-27) ПЕРЕВЫЧИСЛЯЕТ
  `shadowModelView`/`shadowProjection` заново из `createShadowModelView`/`createOrthoMatrix`
  ⇒ шейдерные uniform'ы корректны независимо от `ShadowRenderer.PROJECTION/MODELVIEW`.
  `ShadowRenderTargets.getDepthTexture()` возвращает `mainDepth`, а `depthSourceFb` пишет в
  `mainDepth` ⇒ текстурная проводка верна (sampler `shadowtex0` читает то, что я рендерю).
- ФИКС (deployed 2026-08-29 20:33, bak-20260829-2033→active): в
  `MixinLevelRenderer.iris$renderTerrainShadows` добавлен вызов
  `Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.renderShadows(null))`
  (до terrain, который сэмплит shadow-map; `playerCamera` в нашей реализации не
  используется ⇒ null). Заменён устаревший «NOT IMPLEMENTED»-комментарий.
- Добавлены пробы `[SHADOW]` (ShadowRenderer.renderShadows): (1) вход — halfPlane/res/флаги
  shouldRender*; (2) после рендера — count entities/block-entities + depth-readback центра
  карты (glReadPixels GL_DEPTH_COMPONENT/GL_UNSIGNED_INT, нормализация /0xFFFFFFFF;
  1.0 = пусто/cleared). Подтвердит, что pass реально исполняется и entities пишут depth.
- Статус: `compiled only` → deployed, НЕ проверено в клиенте. Ждём play (Complementary +
  Sildurs + reload) и строки `[SHADOW]` из лога. Если depth-readback < 1.0 и entities>0 —
  pass работает, значит Sildurs-атлас и Complementary-«без изменений» были от того, что
  pass не вызывался; после фикса должны появиться тени сущностей. Terrain-тени (Phase B)
  по-прежнему НЕ сделаны — без terrain-depth в карте terrain self-shadowing отсутствует.

## 2026-08-29 (3) — КРАШ при первом кадре: LWJGL2 glLoadMatrix требует DIRECT FloatBuffer

- Симптом: игра вылетела сразу при первом кадре после деплоя (2). Crash report
  `crash-2026-08-29_20.37.37-client.txt`. Стек:
  `org.lwjgl.BufferChecks.checkDirect` → `GL11.glLoadMatrix` →
  `ShadowRenderer.renderShadows` (строка 452, загрузка shadow-modelview).
- Корень: `GL11.glLoadMatrix` в LWJGL 2.9.4 требует **direct (off-heap) FloatBuffer**;
  я создал `mvBuf = FloatBuffer.allocate(16)` — heap-буфер ⇒ `BufferChecks.checkDirect`
  бросает `IllegalArgumentException` ⇒ непойманное исключение в render-цикле ⇒ краш.
  (Загрузка projection в `IrisRenderSystem.setupProjectionMatrix` использует
  `directFloatBuffer(matrix)` — direct, поэтому прошла; упал только modelview.)
- ФИКС (deployed 2026-08-29 20:49, bak-20260829-2049→active): `mvBuf =
  BufferUtils.createFloatBuffer(16)` (direct). `BufferUtils` уже импортирован.
- УРОК (порт): любой LWJGL2 `glLoadMatrix`/`glReadPixels`/`glTexImage` и т.п. с Buffer
  аргументом требует direct-буфер (`BufferUtils.create*Buffer`, НЕ `FloatBuffer.allocate`/
  `ByteBuffer.allocate`/`FloatBuffer.wrap`). `Matrix4f.fromFloatBuffer(FloatBuffer.wrap(...))`
  в порту пережил — `.get()` работает и с heap, но `glLoadMatrix` строг.
- Статус: `compiled only` → deployed, НЕ проверено в клиенте (ждём повторный play + `[SHADOW]`).

## 2026-09-01 — Shadow architecture fix: matchPass gate + RenderManagerMixin + TileEntityRendererDispatcherMixin

### Что

Архитектурный фикс «2 windows» / «tilted mobs» — entities rendering into the
gbuffer FBO instead of the shadow FBO during the shadow pass.

### Корень (статический анализ + fork comparison)

During the shadow pass, `ShadowRenderer.renderShadows()` calls
`rg.renderEntities()` with the shadow FBO bound and shadow modelview loaded.
During entity rendering, GL state changes can trigger `syncProgram()` →
`matchPass()` → `beginPass()` → `pass.use()` which rebinds the gbuffer FBO.
With the shadow modelview on the stack, entities land in the main framebuffer
— visible as 45° tilted mob ghosts, distance-dependent (shadow frustum
clipping).

Key observations:
1. `matchPass()` guard (`!isRenderingWorld || isRenderingFullScreenPass || isPostChain`)
   does NOT check `isRenderingShadow` → proceeds during shadow pass
2. `getCondition()` checks `isRenderingShadow` and returns `RenderCondition.SHADOW`,
   BUT the shadow pass in ProgramTable may not match the current phase → fallback
   to gbuffer pass → gbuffer FBO bound
3. No `RenderManagerMixin` / `TileEntityRendererDispatcherMixin` exists to gate
   individual entity/TE rendering during shadow pass

### Фикс (4 changes)

1. **`DeferredWorldRenderingPipeline.matchPass()`** — added `|| isRenderingShadow`
   to the guard.  When shadow pass is active, `matchPass()` returns immediately
   and the shadow FBO stays bound.  Added comment explaining the 1.12.2 shadow fix.

2. **`ShadowRenderingState`** — expanded from 2 methods (areShadowsCurrentlyBeingRendered,
   getShadowOrthoMatrix) to include entity filtering:
   - `beginEntityFiltering(boolean renderEntities, boolean renderPlayer, boolean renderBlockEntities)`
   - `shouldRenderEntity(Entity entity)` — checks per-entity: player vs other entities
   - `shouldRenderBlockEntities()` — simple boolean gate

3. **`MixinRenderManager`** (was empty stub) — added HEAD-inject (cancellable) on
   `renderEntityStatic(Entity, float, boolean)` and `renderMultipass(Entity, float)`.
   During shadow pass, cancels entities that fail `ShadowRenderingState.shouldRenderEntity()`.
   Mirrors the fork's `RenderManagerMixin`.

4. **`MixinTileEntityRendererDispatcher`** (NEW) — HEAD-inject on
   `render(TileEntity, float, int)`.  During shadow pass, cancels block entities
   that fail `ShadowRenderingState.shouldRenderBlockEntities()`.
   Registered in `mixins.oculus.json`.

5. **`ShadowRenderer.renderShadows()`** — added `ShadowRenderingState.beginEntityFiltering()`
   call before `rg.renderEntities()` and reset after.

### What this does NOT fix yet

- Shadow gbuffer program binding: the entity program is NOT explicitly bound before
  the shadow entity loop.  Without it, entities render with the last-bound program
  (or fixed-function).  Depth may still be missing from the shadow map.
  This is a separate issue from the FBO rebind — both must be fixed for full
  shadow entity rendering.

### Статус

`compiled only` → deployed 2026-09-01 20:03 (bak-20260901-2003 → active).
НЕ проверено в клиенте.  Ожидаем: entities should no longer appear as tilted
ghosts on screen.  Shadow depth may still be incomplete (missing program binding).

## 2026-09-02 — Shadow entity program binding (#7 fix)

### Находка

During the shadow pass, `matchPass()` returns early (`isRenderingShadow=true`
guard at line 602) — no gbuffer pass is selected, so `Pass.use()` never binds
a GL program.  Entities render with fixed-function pipeline → no depth output
→ shadow depth stays at cleared value (1.0).  This is the root cause of
"mob shadow = atlas texture" (atlas on unit 0 sampled as color) and missing
entity shadows on ground.

The fork (modern Iris) handles this via the layer system: entities are wrapped
in shadow-compatible `RenderType`s that auto-route to the shadow program.
In 1.12.2 there is no layer system, so we bind the shadow program explicitly.

### Fix

1. **`ShadowRenderer`**: added `Runnable shadowEntityProgramBinder` field + setter.
   Before `rg.renderEntities()`, calls the binder (which runs
   `beginPass(table.match(SHADOW, availability))`).  This binds:
   - Shadow FBO (already bound → no-op)
   - Shadow program (`shadow.vsh/fsh`) via `Pass.use()`
   - Alpha test restore + blend mode OFF
   After entity rendering, `Program.unbind()` in finally block.

2. **`DeferredWorldRenderingPipeline.renderShadows()`**: sets the binder to a
   lambda: `() -> beginPass(table.match(RenderCondition.SHADOW,
   new InputAvailability(true, true, true)))`.  After `renderShadows()` returns,
   `beginPass(null)` fully cleans up (restores alpha/blend, unbinds program).

3. **Import added**: `net.coderbot.iris.gl.program.Program` in ShadowRenderer.

### Fork comparison

| Aspect | Fork (modern Iris) | Our fix |
|--------|-------------------|---------|
| Shadow program binding | Layer system wraps entities in shadow RenderType | Explicit `beginPass(shadowPass)` before entity loop |
| Shadow FBO | Already bound before entity loop | Same |
| Entity filtering | Frustum culling before loop | Cancel-at-draw in mixin |
| Block entity filtering | Frustum-based in ShadowRenderer | Cancel-at-draw in TileEntityRendererDispatcher mixin |

### Kill-condition

`[SHADOWDEPTH]` center min drops below 1.0 when entities are near camera.
Entity shadow pixels visible on ground.

### Risk

If the shadow program outputs color (not just depth), entities may appear as
solid color in the shadow map.  Complementary's `shadow.vsh/fsh` typically
writes `gl_FragColor` → may need alpha-to-coverage or depth-only output.

### Статус

`compiled only` → deployed 2026-09-02 19:07 (bak-20260902-1907 → active).
НЕ проверено в клиенте.

## 2026-09-02 — GL resource leaks in pipeline reload (#5 fix)

### Находка

Game crashes after ~6 shader reloads (F3+R) without Java exception — native crash
from accumulated GL resource exhaustion. Root cause: pipeline `destroy()` does not
free all GL resources owned by sub-renderers. Each reload creates new resources
without destroying old ones.

### Leaks found and fixed

| # | Component | What leaked | Severity |
|---|-----------|------------|----------|
| 1 | `CompositeRenderer.Pass.destroy()` | `framebuffer` (GlFramebuffer) per composite pass | HIGH — 6+ FBOs/reload |
| 2 | `FinalPassRenderer.destroy()` | `baseline`, `colorHolder` (GlFramebuffers), `swapPasses[].from`, `finalPass.computes[]` | HIGH |
| 3 | `ShadowRenderTargets.destroy()` | `mainDepth` (GL texture), `depthSourceFb`, `noTranslucentsDestFb` (GL FBOs) | HIGH |
| 4 | `DeferredWorldRenderingPipeline.destroy()` | `colorSpaceConverter` — program + FBO + texture never freed | MEDIUM |

### Fix

1. **`CompositeRenderer.Pass.destroy()`** — added `framebuffer.destroy()` call.
2. **`CompositeRenderer.ComputeOnlyPass.destroy()`** — added `framebuffer.destroy()` call.
3. **`FinalPassRenderer.destroy()`** — added `baseline.destroy()`, `colorHolder.destroy()`,
   `swapPasses[].from.destroy()`, and `finalPass.computes[].destroy()`.
4. **`ShadowRenderTargets.destroy()`** — added `mainDepth.destroy()`, `depthSourceFb.destroy()`,
   `noTranslucentsDestFb.destroy()`.
5. **`ColorSpaceConverter`** — added `default destroy()` method to interface.
   `ColorSpaceFragmentConverter.destroy()` frees program + framebuffer + swapTexture.
   `ColorSpaceComputeConverter.destroy()` frees program.
6. **`DeferredWorldRenderingPipeline.destroy()`** — added `colorSpaceConverter.destroy()` call.

### Design note

`destroy()` methods do NOT null fields after freeing — only call the GL resource's
`destroy()`. This avoids NPE if `process()` is called after `destroy()` due to
race conditions. `GlResource.destroy()` has an idempotent `isValid` guard.

### Kill-condition

20+ shader reloads (F3+R) produce no crash, no OOM, no native error.

### Статус

`compiled only` → deployed 2026-09-02 19:36 (bak-20260902-1936 → active).
НЕ проверено в клиенте.

## 2026-09-02 — GL_INVALID_ENUM (1282) partial fix + GLDebug constant fix

### Находка

Pervasive GL error 1282 (GL_INVALID_ENUM) on every terrain/shadow/translucent pass.
Two confirmed sources:

1. **GLDebug.java:95,117,168** — `glEnable(37600)` uses wrong constant.
   `GL_DEBUG_OUTPUT` = `0x9240` = 37440, not `0x92E0` = 37600.
   Generates one GL_INVALID_ENUM per init.

2. **IrisRenderSystem.enableBufferBlend/disableBufferBlend/blendFuncSeparatei** —
   calls `GL30.glEnablei(GL11.GL_BLEND, buffer)` without checking
   `supportsBufferBlending()`. If the driver doesn't support
   `GL_ARB_draw_buffers_blend` or GL 4.0+, this generates GL_INVALID_ENUM
   every frame when Complementary's bufferBlendOverrides are active.

### Fix

1. **GLDebug.java** — replaced `37600` with `GL43.GL_DEBUG_OUTPUT` (37440) in all 3 locations.
2. **IrisRenderSystem** — added `if (supportsBufferBlending())` guard to
   `enableBufferBlend()`, `disableBufferBlend()`, and `blendFuncSeparatei()`.

### Remaining per-frame 1282

The error still appears after these fixes. Likely from the terrain draw call itself
(`glMultiDrawArraysIndirect` in Relictium) or from another GL state setup. The
error is NOT from GlStateManager calls (all use valid enums). Further investigation
needed.

### Статус

`compiled only` → deployed 2026-09-02 20:05 (bak-20260902-2005 → active).
НЕ проверено в клиенте.

## 2026-09-04 — ComplementaryUnbound_r5.2.2 pack facts (verified from unzipped pack)

### Находка (источник: `I:\MINECRAFT_MODS\Shaders_examples\ComplementaryUnbound_r5.2.2\shaders\shaders.properties`)

1. **No `sun=`/`moon=` directives** → `PackDirectives` defaults `true` → `shouldRenderSun/Moon()=true` →
   `@Redirect` sun/moon passes through (vanilla quads drawn by pack design). Toggle-failure
   theory for solid squares: `DEAD`. Solid squares = vanilla quads sampling wrong texture
   (active-unit leak, Cluster A) or composite-1282 alpha corruption — open, probes shipped.
2. **VERYHIGH profile sets `ENTITY_SHADOWS_DEFINE=-1`** (line 7) → `shadowEntities=false,
   shadowBlockEntities=false` (lines 110–112). Mob shadows off by pack choice in this profile.
   Log `[SHADOW] ent=true` = player only (`shouldRenderEntities||shouldRenderPlayer`).
   "No mob shadows on VERYHIGH" is pack behavior, not a bug — verify on another profile.
3. **`shadow.culling = reversed`** (line 129, active when `COLORED_LIGHTING>0`) rejected by
   `handleBooleanDirective` (`ShaderProperties.java:327,341`, matches log warning). Benign:
   `packCullingState` stored (`ShadowRenderer.java:134`) and never read anywhere else —
   zero behavioral effect. Root-cause theory: `DEAD`.
4. **`shadowDistance=224`** matches log `halfPlane=224.0` exactly — shadow camera setup correct.
5. `COLORED_LIGHTING=256` enables `shadowcomp` + `CUSTOM_IMAGES` voxelization (lines 125–141) —
   live suspect for composite/shadow 1282 alongside quad-renderer state and barrier bits.

### Статус

`verified 2026-09-04` (pack file + code grep, no client needed).

## 2026-09-04 — composite-1282 survives per-pass blend restore (stale-blend DEAD)

### Находка (источник: log-probe сессии 04.09 22:20–22:21, билд bak-20260903-2134 подтверждён
### по mtime jar == build jar; refmap подтверждает оба миксин-маппинга)

`[COMPOSITE] err=1282` >100 кадров константа, `[FINAL]=0` константа — несмотря на
per-pass `restoreBlend()+disableBlend` + `restore()` из 2134. Stale-blend-between-passes
как единственная причина: `DEAD`. Остаются подозреваемые: legacy vertex arrays
`FullScreenQuadRenderer` vs грязное VBO-состояние terrain, `memoryBarrier(40)` без
upstream `SHADER_STORAGE`-бита, FBO/drawBuffers mismatch (`[TERRAIN FB]` чередует
`drawFb 318/323, prog 153/155` с `err 0/1282` по 4), compute/image-проходы (shadowcomp
включён, см. выше). `[GLERR] beginTranslucents=1281` 9× кластером вокруг релоадов —
отдельная ошибка (VALUE, не OPERATION; репортер ≠ генератор по правилу consume-next-error).
`[SKYPROBE]` identity-proj в первом сэмпле — тайминг пробы (чтение до capture), не баг.

### Статус

`verified 2026-09-04` (лог). Фикс открыт.

## 2026-09-04 — probe slice deployed (bak-20260904-2307, commit 67dee97d7)

### Что сделано (`compiled only`, `unverified` в клиенте)

1. `ShadowRenderer`: `setActiveTexture(0)` перед shadow `rg.renderEntities()` +
   TEMPORARY `[SHADOWPROG]` (prog+unit, ~3s). Kill: `Pass.program=null` theory.
2. `MixinLevelRenderer_SunMoonToggle`: HEAD-inject сбрасывает active unit в 0 перед
   ванильными биндами солнца/луны (попытка фикса solid squares) + TEMPORARY `[SKYTEX]`
   (unit+prog на sun/moon draw, ~3s). Kill: leak-vs-shader.
3. `CompositeRenderer.renderAll`: TEMPORARY `[COMPPASS]` per-pass error sweep (~1.5s,
   один общий тег). Kill: какой проход генерирует 1282.
4. Ctor pipeline: one-shot `[PACKCFG]` (sun/moon/entity-флаги + shadowDist). Без троттлинга.

### Статус

`compiled only` → deployed 2026-09-04 23:07 (bak-20260904-2307 → active).
НЕ проверено в клиенте. Ждём: `[SHADOWPROG]`, `[SKYTEX]`, `[COMPPASS]`, `[PACKCFG]` в логе
+ визуально (квадраты солнца, тени, плоскость 128, R-релоад).

## 2026-09-04 — вердикты probes из сессии 23:43–23:47 (билд 2307 подтверждён)

### Находка (источник: log-probe latest.log 135478 строк; `[PACKCFG]` verbatim)

- `[PACKCFG] sun=true moon=true shadowEntities=false shadowPlayer=true
  shadowBlockEntities=false shadowDist=224.0` — конфиг пака в логе, константа.
- `[SHADOWPROG] beforeEntities prog=232 unit=0` (25×), затем `prog=126` (7× после
  релоадов, хендлы новые — ожидаемо). `prog!=0` всегда, `unit=0` всегда. Вывод:
  entities в shadow-мапе рисуются С программой (не fixed-function); unit-ресет
  работает. Какая именно программа (shadow vs gbuffer-entity) — открыт; нужен маппинг.
- `[SKYTEX] sun unit=0 prog=145` (затем `prog=39` после релоадов). `unit=0` всегда →
  leak-theory для квадратов: `DEAD`. Солнце рисуется С шейдерной программой (sky-путь
  через matchPass), квадраты — из sky-шейдера, не из fixed-function-сэмплинга.
- `[SKYTEX] moon` — молчал. Причина найдена статически: общий счётчик инкрементится
  дважды за кадр (sun+moon), moon видит только нечётные → `moon%180==0` недостижимо.
  Инструмент-баг, не рендер-баг. Фикс: раздельные счётчики (в 2356).
- `[COMPPASS] passIdx=0` — только он; 1–9 молчали. Но: общий тег + 5s-окно маскирует
  поздние проходы (первый сбой за окно выигрывает). Неполная изоляция — фикс: sweep
  аккумулирует ВСЕ сбойные индексы в одну строку (в 2356). Побочка: sweep-кадры
  дренируют ошибки до `[COMPOSITE]`-проверки → периодические `[COMPOSITE] err=0`
  будут артефактом пробы, не фиксом.
- `[TERRAIN FB]` чередование `318/323, prog 153/155, err 0/1282` по 4 — два FBO
  пинг-понг; ошибка коррелирует с одной стороной. `err=1280` 1×, `beginTranslucents
  1281` 14× кластером вокруг релоадов (VALUE; репортер ≠ генератор).
- 9 `Shaders Reloaded!` — лог чист (только deprecation-warnings + `No uniform u_BlockTex
  in sodium:chunk_shader_for_shadow`). Коррупция purely visual, в логе следа нет.

### Статус

`verified 2026-09-04` (лог).

## 2026-09-04 — probe corrections + stutter cut (bak-20260904-2356, commit 126686f54)

### Что сделано (`compiled only`, `unverified` в клиенте)

1. SunMoonToggle: раздельные счётчики sun/moon (чинится немая moon-проба).
2. `[COMPPASS]`: sweep пишет все сбойные индексы одной строкой (`errs 0:1282 3:1282`).
3. One-shot `[SHADOWCFG]` (shadow program handle + shadow FBO id) — идентификация
   `[SHADOWPROG]`-чтений (shadow vs gbuffer-entity vs fixed-function).
4. `[TERRAIN FB]`-блок `%30 → %300`: readback'и с direct-буферами каждые 30 кадров
   (~2/с) — вероятный источник статтеров; сигнал сохранён (~5с).

### Статус

`compiled only` → deployed 2026-09-04 23:56 (bak-20260904-2356 → active).
НЕ проверено в клиенте.

## 2026-09-05 — вердикты probes из ULTRA-сессии 00:05–00:08 (билд 2356)

### Находка (источник: log-probe latest.log 79473 строк)

- `[PACKCFG]`: `shadowDist 224→256` в 00:06:47 — ULTRA-допрофиль подтверждён в логе.
- `[SHADOWCFG] prog=117/232/126 fb=13/274/13` + `[SHADOWPROG] prog=232→126 unit=0` —
  после релоадов сходятся (126==126): entities в shadow-мапе рисуются С shadow-программой
  (table.match SHADOW, не null). `Pass.program=null → fixed-function` theory: `DEAD`
  для этого пака. `unit=0` всегда — ресет работает.
- `[SKYTEX] moon` молчит ВНОВЬ, несмотря на раздельные счётчики. Остаток подозреваемых:
  общий ТЕГ `[SKYTEX]` + 5s-окно (sun выигрывает каждый общий кадр) либо ordinal-2
  тихо скипнут (`require=0`). Следствие: развести теги `[SKYSUN]`/`[SKYMOON]`.
- `[COMPPASS] errs 0:1281` константа (14×), дважды `0:1282` вокруг релоада 00:07:54.
  Steady-state composite-ошибка — 1281 (VALUE), не 1282; 1282 — релоад-коррелирован.
  Позже проходов в sweep-строке нет (аккумуляция работает) → генератор — pass 0
  или фаза ДО него (consume-next-error!). Кандидаты: `glUseProgram` stale-хендла,
  `FullScreenQuadRenderer` legacy-arrays, `memoryBarrier(40)` без SHADER_STORAGE-бита,
  compute/image (shadowcomp включён при COLORED_LIGHTING>0).
- Шейдеры ULTRA компилируются чисто: `Shader compilation failed`/`Failed to create
  pass`/`Unsupported|Wrong|Duplicate uniform` — молчат. `No uniform exists` — только
  legacy `u_*` + `u_ModelViewProjectionMatrix` в shadow/terrain/water (normal: шейдеры
  используют `iris_*`). Единственный ERROR — SLF4J StaticLoggerBinder (бенайн).
- **TERRAIN FORK (Cluster E), данные впервые полные:** `after-terrain MAIN
  0.0415,0.0654,0.0957` vs `after-composite MAIN 0.1328,0.1992,0.3516` vs
  `after-deferred == after-terrain`. `DEPTHCOV depthLt1=0 frac=0.0` почти всегда
  (спайки 3–19k px = доли процента; `depth center=1.0`). `colorMask=true×4`,
  `drawCount 0→14` (draws идут!). Вывод: terrain-draws исполняются, но почти ничего
  не растеризуют (цвет ~чёрный, depth пуст); composite поверх рисует небо (ярче).
  "Прозрачный terrain" = terrain clipped/discarded, composite красит небо. Ветка
  "composite портит хорошие данные": `DEAD`. Остаток: вершины улетают мимо экрана
  (modelview×modelOffset mismatch — capture-гипотеза МЕРТВА только для modelVIEW;
  modelOffset-АТРИБУТ не проверен) vs fragment-discard vs depthMask-off.
  Спайки покрытия — entities/hand, у них другой путь.
- 5 `Shaders Reloaded!`, лог чист. Коррупция purely visual.

### Статус

`verified 2026-09-05` (лог).

## 2026-09-05 — transparent terrain: T(cameraPos) premultiply is the mover (fix deployed)

### Доказательство (источники: Relictium source + patched GLSL, всё прочитано)

- Позиции чанков — RENDER-origin-relative: `ChunkGraphicsState.x =
  container.getRenderX() = getOriginX()-8` (Relictium `ChunkGraphicsState.java:13`,
  `ChunkRenderContainer.java:218-219`); пакер складывает относительно него
  (`ChunkRenderRebuildTask.java:84-111`).
- Оффсет — renderOrigin-minus-camera: `getChunkModelOffset(state.getX(), ...)`
  (`MultidrawChunkRenderBackend.java:488`), где `state.getX()` — тот же render origin.
  `-8` сокращаются: `(pos+offset) == worldPos-cameraPos` (player space), точно.
- Патченный шейдер (`patched_shaders/105_gbuffers_terrain_sodium.vsh:452`,
  то же в water 106:415):
  `position = gbufferModelViewInverse * iris_ModelViewMatrix * ((iris_Pos*u_ModelScale) + iris_ModelOffset)`,
  затем `worldPos = playerPos + cameraPosition` (:415).
- При `iris_ModelViewMatrix = gbufferModelView*T(cameraPos)`:
  `position = T(C)*(worldPos-C) = worldPos`, затем `+cameraPosition` = worldPos+C.
  Двойной учёт камеры: весь sodium-путь (terrain+water) рисуется в сотнях блоков
  в стороне — draws идут, покрытия/глубины ноль. Именно наш симптом.
- Корректно — PLAIN camera modelview: `gbufferModelView*(worldPos-cameraPos) ==
  gbufferModelView*worldPos`, т.к. `viewMatrix*cameraPos == 0` (камера — начало view
  space по определению). "Double translation" из коммента 2026-08-27 — ложная
  посылка; upstream делает так же (plain camera modelview).
- Почему умерли только terrain/water: `IrisChunkProgram.setup` — единственное место
  заливки (entities идут другим путём — они и были видны).

### Kill-condition

После деплоя: `after-terrain colortex0` non-black и/или `depthLt1>0` и/или terrain
виден. Если ридбэки идентичны чёрным — гипотеза `DEAD`, возврат к discard/depth.

### Статус

`compiled only` → deployed 2026-09-05 00:34 (bak-20260905-0034, commit 43ea4e42a).
НЕ проверено в клиенте.

## 2026-09-05 — sky-clobber theory killed by mc-source, CHUNKLOC probe shipped

### Находка

1. **Sky-rotated-leftover theory: `DEAD` (mc-source).** `RenderGlobal.renderSky` —
   4× push/pop, симметрично, ноль `matrixMode`-вызовов; после возврата GL_MODELVIEW
   остаётся camera transform от `setupCameraTransform`. Перезахват в `beginClouds`
   безопасен (захватывает камеру). Комментарий в `MixinLevelRenderer` зафиксировал
   kill — не воскрешать без новых доказательств. Порядок ванили подтверждён:
   setupCameraTransform(1329) → renderSky(1349) → renderCloudsCheck(1361) →
   setupTerrain(1369) → SOLID(1381) → entities(1400) → TRANSLUCENT(1460).
2. **Vanilla call order объясняет, почему transclucent "работает", а solid — нет, —
   НЕ объясняет** (обе через `IrisChunkProgram`, одна матрица). Сплит остаётся открыт.
3. **`[CHUNKLOC]` probe (commit 63c320f9f):** one-shot лог locations
   `iris_ModelViewMatrix`/`iris_NormalMatrix` в ctor `IrisChunkProgram` (тот самый путь,
   что кормит `uniformMatrix`). Kill: `-1` на SOLID + valid на TRANSLUCENT объяснило бы
   сплит точно. (Фон: варнинги `No uniform exists` испускает Relictium-бэкенд по legacy
   `u_*`-именам, не наш код.)
4. **Grey billboards + grey entities при наведении (новый симптом 0034):** вероятнее
   всего downstream пустой depth (outline/selectroot Complementary по depth дают мусор
   на пустом буфере) — revisit после terrain, не отдельный срез.

### Статус

`compiled only` → deployed 2026-09-05 01:02 (bak-20260905-0102, commit 63c320f9f).
НЕ проверено в клиенте. Ждём: `[CHUNKLOC]` locations по SOLID vs TRANSLUCENT (+ всё
прежнее: after-terrain ридбэки, `[COMPPASS]` sweep, `[SHADOWCFG]`).

## 2026-09-05 — CHUNKLOC verdict: locations valid everywhere, split sharpens

### Находка (источник: log-probe сессии 01:03–01:06, 3 пака: Reimagined/Sildur/BSL)

- `[CHUNKLOC]`: terrain mvLoc 11/12 (Compl) · 4/5 (Sildur) · 9/10 (BSL), water valid
  везде; shadow `-1/-1` везде (ожидаемо: Phase B не реализован, entities идут своим
  путём). Location-theory: `DEAD`.
- After-terrain: SOLID чёрный + depth пуст на ВСЕХ паках; TRANSLUCENT пишет цвет и
  depth на всех (вода видна: Sildur `0.0,0.5,1.0,0.4`). Non-black SOLID-сэмплы
  (Compl `0.16–0.21`, BSL `0.046`) — это небо под террейном (глубина всё равно 0),
  не terrain. Ветка "composite портит данные": `DEAD` повторно.
- `[COMPOSITE]` чист на Compl/Sildur, `1282` только на BSL; `[COMPPASS]` sweep честно
  показывает только `0:1281` steady (+`0:1282` вокруг релоадов). Ошибка композита —
  pack-specific, отдельная от terrain.
- Grey-текстуры на BSL тоже → downstream пустой depth (outline/selectroot по depth),
  не баг пака. Ревизит после terrain.
- LWJGL2-заметка (вопрос пользователя): `glGetInteger/glIsEnabled/glGetBoolean` живут
  ТОЛЬКО в `GL11` (GL 1.1 entry points); `GL20/GL30`-классы содержат лишь функции,
  введённые в этих версиях. Смешанный стиль `GL11.glGetInteger(GL20.X)` — требование
  2.9.4, не привычка.

## 2026-09-05 — [SOLIDSTATE] + [SKYMOON] slice (bak-20260905-0112, commit 0e9e5242f)

### Что сделано (`compiled only`, `unverified` в клиенте)

1. `IrisChunkProgram.setup`: TEMPORARY `[SOLIDSTATE]` (имя программы + depthTest/func/
   mask, cull, frontFace, scissor, blend, alphaTest; троттлинг ~3s — 8 sync-поинтов).
   Kill: сплит состояния SOLID vs TRANSLUCENT = корень; идентичность = discard/
   attribute/VBO-подозреваемые дальше.
2. SunMoonToggle: `[SKYMOON]` отдельный тег (общее 5s-окно давало солнцу выигрывать
   каждый общий кадр). Заодно отвечает, применяется ли вообще ordinal-2 redirect.

### Статус

`compiled only` → deployed 2026-09-05 01:12 (bak-20260905-0112 → active).
НЕ проверено в клиенте. Ждём: `[SOLIDSTATE]` по SOLID vs TRANSLUCENT, `[SKYMOON]`,
after-terrain ридбэки.

## 2026-09-05 — re-probe: moon жив, камера двигалась, SOLIDSTATE слеп к translucent

### Находка (источник: log-probe, точные строки)

- `[SKYMOON] moon unit=0 prog=148/41/40` ×5 — redirect работает, луна рисуется через
  sky-шейдер с unit 0. Ночной plane остаётся визуальным вопросом (квадрат? за луной?).
- Камера двигалась между чёрными и ненулевыми сэмплами — НО в 01:17:25 та же камера
  даёт SOLID-чёрный: solid действительно пуст, не артефакт взгляда в небо.
- `[SOLIDSTATE]` 5/5 только terrain: общий static-счётчик крутится в основном на
  terrain-сетапах (их сотни за кадр), translucent не попал ни разу. Фикс: key с
  детекцией изменений (имя программы в ключе → каждая программа логируется минимум
  раз) + alphaFunc/alphaRef в выводе (в 0128). Заодно пойман compile-error
  `ResourceLocation + boolean` (в Java это не конкатенация).
- Урок идентификации билда: теги не различают 2356 vs 0034 vs 0112; впредь сверять
  mtime jar == build jar до вердиктов (bash Get-Item).

## 2026-09-05 — [SOLIDSTATE] v2 + Sturmvergleich (bak-20260905-0128, commit 2e40e2b41)

### Что сделано (`compiled only`, `unverified` в клиенте)

`IrisChunkProgram.setup`: change-detection ключ + `alphaFunc`/`alphaRef`.
Kill: любое различие SOLID vs TRANSLUCENT = корень; идентичность = discard/
attribute/VBO-подозреваемые.

### Статус

`compiled only` → deployed 2026-09-05 01:28 (bak-20260905-0128 → active).
НЕ проверено в клиенте.

## 2026-09-05 — зонд-убийца: SOLIDSTATE бросал исключение и валил SOLID-слой

### Находка (источник: log-probe сессии 15:20–15:22 + чтение кода)

- `Error rendering chunk layer: SOLID` + `IllegalArgumentException: Number of
  remaining buffer elements is 1, must be at least 16` в
  `IrisChunkProgram.setup:78` через `GL11.glGetFloat` — >100×, каждый кадр.
  Причина: LWJGL2 `glGetFloat(pname, buffer)` требует 16 remaining floats
  (матричный рид); 1-float буфер моей `[SOLIDSTATE]`-пробы бросал исключение
  ВНУТРИ `setup()` — до `irisProgramUniforms.update()`, семплеров и заливки
  modelview. Relictium ловит это на уровне СЛОЯ: один бросок роняет весь SOLID
  за кадр. Сотни solid-сетапов vs единицы translucent → solid мёртв всегда,
  translucent почти всегда жив. Именно наблюдаемый сплит.
- Побочки того же корня: `[SOLIDSTATE]` молчал (throw до `Probe.log`);
  near-эффекты/частицы — solid-квадраты с альфой (слой валится mid-frame,
  состояние кривое). "Effects look correct" вдали + квадраты вблизи — консистентно.
- Урок в AGENTS.md-стиле: пробы в hot path обязаны не бросать исключений
  (скалярные геттеры; в идеале try/catch вокруг тел проб).
- Фикс (commit 0e7b3ada1): скалярный `GL11.glGetFloat(pname)`. Побочный эффект:
  впервые solid-сетапы complete — вкупе с plain-camera modelview (0034) terrain
  имеет шанс появиться.

### Kill-condition

`Error rendering chunk layer: SOLID` исчезает из лога + `[SOLIDSTATE]` начинает
писаться + after-terrain/depth оживают. Если слой продолжит валиться — смотреть
следующее исключение (там же).

### Статус

`compiled only` → deployed 2026-09-05 15:30 (bak-20260905-1530 → active).
НЕ проверено в клиенте.

## 2026-09-05 — 1530-verdict: слой больше не валится, solid-state textbook, terrain пуст

### Находка (источник: log-probe сессии 15:32–15:39, билд 1530)

- `Error rendering chunk layer`: 0 совпадений — throw-fix `verified`, сетапы complete.
- `[SOLIDSTATE]` ×1: `depthTest=true depthFunc=515(LEQUAL) depthMask=true cull=true
  frontFace=2305(CCW) scissor=false blend=false alphaTest=false func=516 ref=0.5` —
  textbook для solid terrain. Translucent в сэмпл не попал (ротация счётчика),
  v2-change-detection это чинит.
- After-terrain MAIN center `0.0` + `frac=0.0` константа на SOLID; ground-точка видит
  НЕБО (0.6,0.59,0.68) — terrain не добавляет ничего. 4th pass даёт малые frac
  (entities/water). Draws до 458/шт, FBO complete, юниты/локации валидны.
- `[COMPPASS]`: `0:1282` до релоада → `0:1281` после; `[TERRAIN FB]`/`beginTranslucents`
  повторяют паттерн. 1282 — релоад-коррелирован, steady — 1281@pass0.
- `[SKYSUN]+[SKYMOON]` оба живы (147/148 → 39/40 после релоада), unit=0.
  `[SHADOWCFG] prog 117→232→126` сходится с `[SHADOWPROG]` — shadow program биндится.

## 2026-09-05 — [MVVALS] probe (bak-20260905-1544, commit 1d2d8cfa5)

### Что сделано (`compiled only`, `unverified` в клиенте)

`IrisChunkProgram.setup`: TEMPORARY `[MVVALS]` — translation захваченной modelview vs
`getUnshiftedCameraPosition` (чисто Java-чтения + try/catch: пробы не бросают).
Kill: `|mvT|~0` при `|cam|` в сотнях = capture не камера (чинить точку захвата);
`mvT≈-R·C` = матрицы как семейство `DEAD`, идти в discard/attribute/VBO.

### Статус

`compiled only` → deployed 2026-09-05 15:44 (bak-20260905-1544 → active).
НЕ проверено в клиенте. Ждём: `[MVVALS]`, `[SOLIDSTATE]` по программам.

## 2026-09-05 — static exhaustion note + DEBUG_SOLID_RED experiment

### Разбор (источники: patched 105/106 GLSL, ProgramSamplers/SamplerBinding, Relictium backend)

- Всё статически проверенное — чисто: locations, state, FBO-complete, draws идут,
  семплеры external-inherit (как форк), матрицы V⁻¹·V сокращаются тождественно.
- Vanilla vs Iris: VBO/меши/команды/VAO общие (ваниль рендерит те же меши OK) —
  остаются только program/uniforms/samplers/FBO/state/timing. Fragment 105:
  `color=textureAF(tex)` + `if (color.a<=1e-5) discard` (water такого нет —
  консистентно со сплитом solid/void vs water/visible, но не доказано).
- `[ATLAS BIND]` единичный `sampler=NOT FOUND` + attribs −1 — транзиент
  (программа mid-link/recycled handle), не систематика.

## 2026-09-05 — DEBUG_SOLID_RED bilateral (bak-20260905-1639, commit dbece3c1e)

### Что сделано (`compiled only`, `unverified`, REVERT после вердикта!)

`IrisChunkProgramOverrides.createFragmentShader`: SOLID-фрагмент закорочен на
`gl_FragData[0]=red; return;` (без сэмплинга, без discard). Kill bilateral:
красный terrain = геометрия/матрицы/VBO/FBO/растеризатор в порядке, корень —
fragment sampling/discard (atlas-путь); всё равно пусто = фрагменты не доходят
(clip/VBO/ranges/FBO-target). Лог-метка `[DEBUGRED]` подтверждает применение.

### Статус

`compiled only` → deployed 2026-09-05 16:39 (bak-20260905-1639 → active).
НЕ проверено в клиенте. Ждём: красный terrain да/нет (+ after-terrain/depth).

## 2026-09-05 — red verdict: NO red + the flip() post-mortem (both decisive)

### Находка (источник: log-probe сессии 16:40–16:45; чтение JOML MemUtil/Matrix4f)

1. **`[DEBUGRED]` applied 13×, zero red pixels anywhere** → fragments never reach
   the rasterizer (geometry/clip/VBO/ranges/FBO-target branch). НО с оговоркой:
   билд ронял слои исключением (п.2), так что вердикт смешанный — повтор после фикса.
2. **Механизм IOB найден чтением кода, не гаданием:** LWJGL2-нативные GL-записи НЕ
   двигают position буфера. `clear() → glGetFloat (pos стоит 0) → flip()` схлопывает
   limit в 0 → JOML-`set` (абсолютное чтение от `position()=0`, `MemUtil:1997`,
   `Matrix4f:2296-2298`) умирает на индексе 0. Оригинальный capture-путь (без flip)
   был корректен всегда. Урок: нативные записи ≠ NIO relative-put.
3. `[SKYSUN]+[SKYMOON]` оба живы (147/148 → 39/40; разово 0/0 mid-reload = транзиент).
   Dusk-трекинг `[SKYPROBE]` day→dusk совпадает с репортом юзера про ночь.
4. Ночной black-band кандидат: sunrise/sunset fan (ordinal 0 — единственный draw в
   `renderSky`, который мы не трогаем) через sky-шейдер в сумерках. Отдельный срез.

## 2026-09-05 — flip removed + setup hardened (bak-20260905-1653, commit 3d373ec42)

### Что сделано (`compiled only`, `unverified` в клиенте)

Без `flip()` + try/catch с captured-fallback: setup() больше никогда не роняет слой.
Заодно это ПЕРВЫЙ билд, где live-матричный эксперимент реально исполняется (до этого
он умирал до заливки) — вердикт bilateral из 1610 наконец валиден.

### Статус

`compiled only` → deployed 2026-09-05 16:53 (bak-20260905-1653 → active).
НЕ проверено в клиенте. Ждём: terrain (впервые с живым экспериментом), `[MVVALS]`
`|mvT|` (валидация рида), отсутствие layer errors.

## 2026-09-05 — Relictium review + TRUE camera capture (bak-20260905-1743)

### Находка

- **Relictium-правки юзера — benign:** PBR-форматы закомментированы, `uCameraPosition`
  Y-фикс (корректен), +176 строк проб в multidraw-бэкенде, parity-комментарий в
  `ChunkRenderShaderBackend`. Ничего ломающего terrain.
- **Парадокс "ваниль работает" — разрешён:** `ChunkProgram.setup:73-74` грузит
  `u_ModelViewProjectionMatrix` из `GameRendererContext` ← `AccessorActiveRenderInfo`
  (полная камера С трансляцией, не GL-стек). Ваниль/Relictium никогда не зависели от
  GL-стека — поэтому и живы. Наш override брал GL-стек (без трансляции) — поэтому мёртв.
- **Фикс в источнике (commit 9a60ab017):** `MixinLevelRenderer.iris$captureMatrices`
  синтезирует translation `-R*C` (interpolated eye, partialTicks сквозняком) —
  ЕДИНАЯ true camera matrix для всех потребителей (sodium override, uniforms, sky,
  frustum). Sodium setup — обратно plain captured + парный inverse напрямую.
  Ротация (bob/hurt) — ровно как ваниль рендерит. Blast radius осознан: capture
  чинит и frustum/небо заодно (им тоже нужна true matrix, как upstream).

### Kill-condition

Terrain + depth + `[MVVALS] |mvT|~=|cam|`. Иначе — смотреть лог, не гадать.

### Статус

`compiled only` → deployed 2026-09-05 17:43 (bak-20260905-1743 → active).
НЕ проверено в клиенте.

## 2026-09-05 — rotation-only stack PROVEN + translation synthesis (bak-20260905-1724)

### Находка

- `[MVVALS]` на LIVE-риде: `|mvT|~=1.6` при `|cam|~=220` — GL modelview 1.12.2 НЕ
  несёт camera translation вообще (ваниль транслирует per-object; bob-scale остатки).
  Следствие для строки 454 (`gl_Position = proj * gbufferModelView * position`):
  при rotation-only V получается сдвиг на `-R*C` (сотни блоков) — terrain мимо
  экрана на всех билдах со всеми вариантами матриц. Именно наблюдаемое.
- Почему вода/сущности живы: им либо не нужен translation (направления), либо свой путь.
- Фикс строго хирургический (только sodium-путь, commit 7b7671490):
  translation-колонка заменена на `-R*C` из unshifted eye pos; парный
  `gbufferModelViewInverse` залит напрямую из той же локальной матрицы (консистентная
  пара по построению, не зависит от uniforms-системы); normal — как раньше.
  Остальные потребители capture (entities/sky/frustum) не тронуты — они работают.

### Kill-condition

Terrain виден + depth пишет + `[MVVALS] |mvT|~=|cam|`. Иначе — смотреть, ЧТО
именно в логе отличается (а не гадать дальше).

### Статус

`compiled only` → deployed 2026-09-05 17:24 (bak-20260905-1724 → active).
НЕ проверено в клиенте.

## 2026-09-05 — 4-way terrain comparison (vanilla/fork/upstream/ours) + live-matrix experiment

### Находка

- **Vanilla (mc-source):** `EntityRenderer.renderWorldPass:1366/1457` биндит атлас
  на текущем (дефолтном) юните ПЕРЕД слоями; `renderBlockLayer` сам не биндит;
  `bindTexture` идёт на CURRENT unit; `WorldVertexBufferUploader.draw` — только
  upload+draw, без текстур/blend/alpha.
- **Upstream (iris-ref, modern Iris):** terrain-семплеры строит `IrisRenderingPipeline`,
  atlas (`tex`) на юните 0 (+lightmap 2), id из `pass.getAtlas()`, бинд per-draw в
  `setupState` (не в `use`).
- **Fork (`I:\MINECRAFT_MODS\Oculus/oculus-1.12.2`, `net.oculus`) — НАЙДЕН:**
  `OculusRelictiumChunkProgram.setup:59-80` = `bindUniforms → super.setup →
  bindSamplers+bindImages → uploadIrisMatrices`; матрицы из **LIVE GL-стека**
  (`MatrixState`: `glGetFloat` в момент отрисовки), inverse/transpose/MVP локально;
  offset — per-vertex attribute (как у нас); семплеры EXTERNAL (наследуют текущий
  GL-бинд; атлас — ванильный/Relictium-бинд 1366/1457 + `MixinWorldRenderer` per-layer).
  Capture (`capturePostCameraSetup`) — только для НЕ-terrain пути.
- **Ours vs fork, ключевое расхождение:** матрицы terrain — captured once-per-frame
  (у нас) vs live-at-draw (форк). Остальное совпадает (attribute-offset, external
  atlas inheritance, setup order).
- `[MVVALS]` (`|mvT|~1.6` при `|cam|~220`) при живом GL-стеке обязан показать
  `|mvT|~|cam|`, если стек держит камеру — заодно валидирует сам рид.

## 2026-09-05 — EXPERIMENT: live GL modelview (bak-20260905-1610, commit 98798d59e)

### Что сделано (`compiled only`, `unverified` в клиенте)

`IrisChunkProgram.setup` читает modelview live из GL-стека (reused static buffer,
clear+flip — корректно при любом JOML-индексировании), зеркало форка.
Kill bilateral: terrain появился = capture был stale/garbage (и `[MVVALS]` покажет
`|mvT|~|cam|`); всё так же чёрный = матрицы как семейство `DEAD`, идти в
sampler/discard/VBO (атлас-discard `color.a<=1e-5` + `tex`-биндинг — следующие).

### Статус

`compiled only` → deployed 2026-09-05 16:10 (bak-20260905-1610 → active).
НЕ проверено в клиенте. Ждём: terrain видим? `[MVVALS]` значения? after-terrain?

## 2026-09-05 — [DRAWSNAP] draw-bracket probe (bak-20260905-1853, commit f9af56c67)

### Что сделано (`compiled only`, `unverified` в клиенте)

`MixinChunkRenderShaderBackend`: snapshot FBO+viewport+program+VAO+unit на backend
begin vs backend end каждого terrain-слоя (троттлинг ~300, один тег). Kill: DIFF
или безумные значения (FBO 0, viewport 0, prog 0) = корень (дивертер между сетапом
и отрисовкой); идентичные sane-брекеты = экзонируют draw-bracket, остаются
VBO-ranges/discard.

### Статус

`compiled only` → deployed 2026-09-05 18:53 (bak-20260905-1853 → active).
НЕ проверено в клиенте. Ждём: `[DRAWSNAP]` begin/end по слоям.

## 2026-09-05 — bind=self PROVEN + mob-sky mechanism + [ENTPHASE] (bak-20260905-2049)

### Находка

- `[SOLIDSTATE] bound=16 self=16` verbatim — оверрайд биндится на свои сетапы,
  аплоады land. Binding theory: `DEAD` (доказано, не предположено). Ранний репорт без
  полей — артефакт конденсации log-probe, урок: decisive-строки требовать verbatim.
- Mob-sky-texture: entity vertex идёт через `ftransform()` (fixed-function, вне
  досягаемости capture) — позиции entities capture'м НЕ ломаются. Остаток: фаза
  (SKY-stuck?) или sampler-unit. `[ENTPHASE]` в `MixinBufferSource` (фаза+prog+unit+fb
  на vanilla immediate draws, change-detection) — убьёт SKY-stuck в любую сторону.
- West-stretch: composite `wpos` теперь true-world (было без +C) — volumetric
  re-anchoring; дальше только со скриншотом/временем суток.

## 2026-09-05 — [ENTPHASE] probe (bak-20260905-2049, commit c38f343d6)

### Статус

`compiled only` → deployed 2026-09-05 20:49 (bak-20260905-2049 → active).
НЕ проверено в клиенте. Ждём: `[ENTPHASE]` по фазам (entities под SKY?),
DRAWSNAP, red, depth.

## 2026-09-05 — ПЕРВЫЙ textured terrain с depth (сессия 22:44–22:47)

### Находка (источник: log-probe; билд по времени — 2243)

- `after-terrain MAIN`: чёрный до 22:45:28, затем ТЕКСТУРНЫЕ лит-значения
  (`0.95,0.76,0.57` dirt-tan; `0.71/0.96/1.5`, `0.93/1.18/1.78` HDR) — НЕ красный
  (`1.0,0.0,0.0` — ноль хитов), хотя `[DEBUGRED]` сработал 6×.
- `DEPTHCOV`: был `frac=0.0`, spikes до `0.328` (32% покрытия!).
- `[DRAW COUNT]` рамп до 684. Слои без ошибок. `[MVVALS]` значения не запрошены —
  нужны в след. проходе.
- Интерпретация открыта (три кандидата): (a) reconciled true-local matrix заработала,
  а red-инъекция молча не применилась к рабочей генерации программ (5 pack loads —
  генерации плодятся; `[DEBUGRED]` подтверждает создание, не использование);
  (b) draws идут мимо оверрайда (stale/vanilla программа с корректным MVP);
  (c) частичный эффект. Различение — ТОЛЬКО визуалом юзера (текстуры правильные?
  placement под ногами?) + `[MVVALS]`-значения.
- `[COMPPASS]` steady `0:1282` (pass 0), sweep-аккумуляция работает; `[FINAL]` чист;
  composite-ошибка живёт отдельно от terrain (terrain рисуется ВОПРЕКИ ей).

### Статус

`verified 2026-09-05` (лог: textured+depth впервые). Ждём визуального подтверждения.

## 2026-09-05 — A/B: revert-билд true-capture (bak-20260905-2112, commit 62f52415f)

### Мотивация

Репорт: мобы в текстуре неба + растяжение неба/облаков на запад — приписаны моим
последним изменениям. Единственное поведение-изменяющее изменение в окне —
true-capture 1743 (всё остальное — read-only пробы). Честный ответ — только A/B:
`IRIS_TRUE_CAMERA_CAPTURE=false` (дефолт) = поведение всех билдов до 1743.
Чистый revert одного флага, больше ничего не тронуто (пробы/юнит-ресеты/бленд —
как были). `[MVVALS]` в этом билде покажет `|mvT|~=1.6` (маркер стороны A).

### Kill-условия

- Симптомы (sky-mobs, west-stretch) ИСЧЕЗЛИ на revert → true-capture их автор
  (чинить потребителей: outline-branch, sun-vector w=1, volumetric re-anchor —
  либо оставить revert + пойти формулой форка `u_MVP` для terrain).
- Симптомы ОСТАЛИСЬ → change exonerated, флаг обратно в true, искать в другом месте.

### Статус

`compiled only` → deployed 2026-09-05 21:12 (bak-20260905-2112 → active).
НЕ проверено в клиенте. Ждём A/B-вердикт + те же пробы.

## 2026-09-05 — reconciled design: rotation-only global + true matrix sodium-local

### Разбор

- A/B-вердикт пользователя: на revert (rotation-only capture) небо/мобы в порядке.
  Вывод: потребители shared capture (sky-юниформы, outlines, volumetric wpos,
  frustum) были настроены на rotation-only — true-capture их регрессит.
- Но sodium-террейну (строка 454: `proj * gbufferModelView * position` с player-space
  `position`) нужна TRUE V. Разрешение без отката: capture остаётся rotation-only
  глобально (флаг false), а `IrisChunkProgram.setup` синтезирует TRUE V ЛОКАЛЬНО
  (live GL rotation + `-R*C`, парный inverse напрямую — та же математика, blast
  radius только sodium-путь). Действует как 1724, но shared state не трогает.
- Sildur/BSL terrain: та же explicit-цепочка (`V⁻¹·V`, `+C`, `proj·V`), те же выводы;
  Sildur без discard — лишний довод за геометрию/placement, не discard.

## 2026-09-05 — reconciled build (bak-20260905-2243, commit a8d399640)

### Статус

`compiled only` → deployed 2026-09-05 22:43 (bak-20260905-2243 → active).
НЕ проверено в клиенте. Ждём: terrain (red? textured? placed?) + небо/мобы без
регресса + `[MVVALS] |mvT|~=|cam|` на sodium-программах.

## 2026-09-05 — sampling bias: translucent/shadow setups never sampled (fix shipped)

### Находка

- Ретроспектива всех `[SOLIDSTATE]`/`[MVVALS]`: сэмплы почти всегда terrain (или
  water) — static-счётчик крутится на сотнях terrain-сетапов за кадр и почти никогда
  не попадает на translucent/shadow. Вывод "translucent работает" держался на
  readback-данных (depth пишет), а не на сравнении состояний — сравнение как таковое
  не состоялось ни разу. Честная фиксация вместо выводов.
- Фикс (commit 9f418af6a): first-sighting bypass — `loggedProgNames.add()` перед
  гейтом; каждая программа сэмплируется минимум раз (дешёвый HashSet-check каждый
  сетап, тяжёлые GL-риды только при первом появлении + по счётчику). `[MVVALS]`
  делит тот же bypass.

## 2026-09-05 — first-sighting build (bak-20260905-2323, commit 9f418af6a)

### Статус

`compiled only` → deployed 2026-09-05 23:23 (bak-20260905-2323 → active).
НЕ проверено в клиенте. Ждём: `[SOLIDSTATE]`/`[MVVALS]` ПО ВСЕМ программам
(впервые), terrain/red/depth.

## 2026-09-05 — mismatch-анализ: только глобально-true архитектура консистентна

### Разбор

- Локальный TRUE (только sodium) + rotation-only readers = рассинхрон миров:
  райтер пишет TRUE-view, ридер с rotation-only инверсом декодирует `P-C`, и лишь
  те ридеры, что прибавляют `cameraPosition`, выживают (`composite:549` да,
  `composite:449-453` shadow-путь и `GetSunVector w=1` — нет/со сдвигом).
- Обратная комбинация не лучше. Единственная архитектура без mismatch-класса —
  ОДНА true-матрица везде (upstream). A/B-вердикт за revert признан сконфаунженным:
  pack switches + релоады в каждой тестовой сессии, spider-bloom — reload-roulette,
  контролируемого same-spot сравнения не было.
- `IRIS_TRUE_CAMERA_CAPTURE=true` (commit 5140cdbfc). Честный тест: тот же спот,
  без R, скриншот. Подтверждённая чистая регрессия неба/мобов → съем точечно
  с доказательством, а не откатом вслепую.

## 2026-09-05 — A/B TRUE clean test (bak-20260905-2343, commit 5140cdbfc)

### Статус

`compiled only` → deployed 2026-09-05 23:43 (bak-20260905-2343 → active).
НЕ проверено в клиенте. Ждём: terrain (red? placed?) + небо/мобы + MVVALS,
всё в чистой сессии без R.

## 2026-09-06 — silent-fallback audit + FORKCLIP (bak-20260906-0043, commit 619194ea8)

### Разбор по методологии юзера (все тихие дефолты solid-пути проверены)

- `getProgramOverride → null` (скип бинда): не случается (override существует,
  `[TERRAIN PROG]` handle константен). `table.match → null → beginPass(null)`:
  не случается (match non-null, FBO биндится — DRAWSNAP `end fb=318/57`).
- Локации `-1` → скип заливки: `CHUNKLOC` валидны (mv 7/16-water 26) — кроме shadow
  (ожидаемо, Phase B нет). Сэмплеры с `-1` скипаются штатно.
- Tracked-vs-raw divergence (DSA-предупреждение AGENTS.md): реально для текстур
  (atlasSize читает tracked unit 0), но влияет только на ЦВЕТ, не на depth —
  для void не подходит (depth пуст — значит, фрагментов нет вообще).
- Empty-pipeline skips (`ifPresent`): реальны, но только в reload-окне (в steady
  пайплайн жив — COMPPASS/sky-пробы идут). Кандидат на reload-roulette, не на void.
- Остаток после аудита: clip-all позиций, ranges beyond-first, FBO/viewport в момент
  draw, VAO-слоты в момент draw.

## 2026-09-06 — FORKCLIP bilateral (bak-20260906-0043)

### Что сделано (`compiled only`, `unverified`, REVERT после вердикта!)

`createVertexShader` для `GBUFFER_SOLID`: строка
`gl_Position = gl_ProjectionMatrix * gbufferModelView * position;` заменена на
`gl_Position = u_ModelViewProjectionMatrix * vec4((iris_Pos*u_ModelScale) +
iris_ModelOffset.xyz, 1.0);` — формула форка/ванили через Relictium-MVP
(ActiveRenderInfo, всегда корректна). Те же входы, те же varyings, тот же
red-фрагмент. Лог-метка `[FORKCLIP]` подтверждает применение/пропуск.
Kill bilateral: красный terrain = V-цепочка была виновата (перманентный фикс —
формула форка в трансформере); всё равно пусто = вершинная математика оправдана
ЦЕЛИКОМ (все варианты!), остаются только draw-time unknowns.

### Статус

`compiled only` → deployed 2026-09-06 00:43 (bak-20260906-0043 → active).
НЕ проверено в клиенте. Ждём: красный terrain да/нет (+ `[FORKCLIP]` в логе).

## 2026-09-06 — horizon EXONERATED + sky-rotation mechanism found (no code change)

### Находка

- **Horizon box невиновен (mc-source).** `RenderGlobal.renderSky` НЕ двигает небо за
  игроком по XZ (только Y-подвижки 1464/1518 для подземелья); купол центрирован тем,
  что modelview — rotation-only. Наш `renderHorizon` рисует тем же rotation-only
  стеком → центрирован корректно, как ваниль. Теория origin-lock: `DEAD`.
  (Боковое наблюдение: `renderHorizon(matrix)` игнорирует аргумент — безвредно,
  т.к. берёт текущий GL-стек; чистить позже.)
- **Механизм sky-rotation найден:** composite-volumetrics считают `wpos` через
  `gbufferModelViewInverse × viewPos`. При rotation-only инверсе wpos = player-space
  БЕЗ +C, а дальше `+ cameraPositionM` (дрейф, не полная C!) → облака заякорены
  относительно КАМЕРЫ, а не мира → вращаются/тянутся за камерой. Именно симптом
  юзера (запад/X + инверсия pitch — view-aligned якорь). True-capture чинит якорь
  (wpos становится мировым) — т.е. rot-механизм указывает НА true как фикс,
  противоположно A/B-вердикту. Разрешение — только контролируемый тест 2343.
- ВыводRelations: небо/облака/мобы на 2343 (true global) — единый чистый тест решает
  сразу terrain + sky-rotation + mob-sampler в обе стороны.

## 2026-09-06 — RED CONFIRMED: geometry path fully exonerated, V-chain dead

### Находка (источник: визуал юзера + лог `[FORKCLIP]` applied)

- Юзер: ВСЁ КРАСНОЕ в радиусе ~20 чанков от 0,0; дальше белое. Red = solid draws
  растеризуются: геометрия/VBO/ranges/VAO/FBO/draws/программа/стейт — ВСЁ работает.
  (Радиус ~20 = загруженные чанки вокруг спавна; белое дальше = небо/void за
  render distance, не баг рендера.)
- Единственное отличие FORKCLIP-сборки от всех предыдущих: формула клипа
  `u_MVP × (pos+offset)` вместо `proj × gbufferModelView × (V^-1·V·(...))`.
  Вывод: V-цепочка (все её варианты: T(C), plain, live, synthesized, true-capture —
  каждый с доказательством "корректности") была НЕПРИГОДНА в рантайме, а MVP-форма
  работает с первого кадра. Вероятный механизм: пара V^-1/V расходилась в рантайме
  (тайминги апдейтов uniforms-system vs прямых заливок), а single-matrix MVP такого
  класса ошибок не имеет в принципе.
- Следствие: перманентный фикс = формула форка (уже работает), red revert → цвета.

## 2026-09-06 — red revert, FORKCLIP stays (bak-20260906-0058, commit 3279e2e12)

### Статус

`compiled only` → deployed 2026-09-06 00:58 (bak-20260906-0058 → active).
НЕ проверено в клиенте. Ждём: ТЕКСТУРЫ (alpha-discard держится?) + placement
(под ногами, не сдвинут?) + небо/мобы/тени следом.

## 2026-09-06 — black terrain: это свет, не геометрия (факел-тест + lmCoord-трек)

### Находка

- Юзер: геометрия на месте, текстуры + альфа (листва/стекло) корректны, но ВСЁ
  чёрное; поставленный факел света не даёт. Вывод: diffuse path жив, мёртв LIGHT
  path (ни скайлайт, ни блоклайт). Матрицы/семплеры-атласа/VBO/FBO — вне подозрений
  по этому симптому (иначе не было бы ни текстур, ни альфы).
- Цепочка lmCoord: атрибут `iris_LightCoord` забинден (Overrides:176), матрица
  `iris_LightmapTextureMatrix` регистрируется (`BuiltinReplacementUniforms:21`,
  константа корректна `(x+8)/256`), сэмплер `lightmap`→unit 1 external-inherit.
  Подозрение: содержимое/бинд unit 1 в момент solid draws (enableLightmap вокруг
  слоёв есть и у ванили, и у Relictium-overwrite — но инвалидация?).
- `[SOLIDSTATE]` расширен (bak-20260906-0114, commit 33ad5380d): `tex0=`/`tex1=`
  (биндинги юнитов 0/1 в момент сетапа, active unit восстанавливается).
  Kill: tex1=0/мусор/нестабилен = misbind (vs entities, у которых свой путь);
  tex1=lightmap стабильно = копать CONTENT (updateLightmap?) или lmCoord-значения.

### Статус

`compiled only` → deployed 2026-09-06 01:14 (bak-20260906-0114 → active).
НЕ проверено в клиенте. Ждём: `[SOLIDSTATE] tex0/tex1` + ответы: мобы/рука
освещены или чёрные? ночью один факел освещает хоть что-то?

## 2026-09-06 — per-pack split: геометрия везде села, чёрный только у сложных паков

### Находка (источник: log-probe сессии 01:22–01:26, 5 паков; визуал юзера)

- BSL: MAIN тёмно-серый + depth 0.76–0.87 — рисует (юзер: светло). Unbound/Reimagined/
  EnhDefault: MAIN чёрный + depth до 0.99 (геометрия ложится, цвета нет). Vibrant:
  оливковый→чёрный + depth. `[SOLIDSTATE] tex0=10 tex1=14` константа везде.
- `[FORKCLIP]` применился везде кроме EnhDefault (`target NOT FOUND` — другой формат
  строки!). `[CHUNKLOC]` terrain mvLoc: Unbound/BSL −1, остальные валидны — разные
  генерации программ, не единый объект.
- Вывод: красный/текстурный вопрос свёлся к "КАКАЯ программа рисует solid":
  `[TERRAIN PROG]` писал только хендлы. Commit a887f5368 добавляет имя программы.
- `[COMPPASS]`/`[COMPOSITE]` варьируют по пакам (1282 Unbound/BSL, 0 остальные) —
  композит отдельно от terrain, как раньше.

## 2026-09-06 — override identity probe (bak-20260906-1746, commit a887f5368)

### Статус

`compiled only` → deployed 2026-09-06 17:46 (bak-20260906-1746 → active).
НЕ проверено в клиенте. Ждём: `[TERRAIN PROG] name=` vs `curProg` в draws.

## 2026-09-06 — NODISCARD bilateral (bak-20260906-1912, commit ef1858b07)

### Что сделано (`compiled only`, `unverified`, REVERT после вердикта!)

Убран ТОЛЬКО `if (color.a <= 1.0E-5f) discard;` из SOLID-фрагмента (сэмплинг,
освещение, varyings — всё как было). Лог-метка `[NODISCARD]` подтверждает
применение/пропуск. Kill bilateral: terrain появился (любые цвета + depth) —
discard убивал всё (alpha~=0), дальше копаем ПОЧЕМУ alpha 0 (UV vs sampler);
всё равно пусто — discard оправдан вместе с red-доказательством геометрии,
остаются только draw-time unknowns (ranges beyond-first, VAO-слоты в момент
draw, FBO/viewport в момент draw).

### Статус

`compiled only` → deployed 2026-09-06 19:12 (bak-20260906-1912 → active).
НЕ проверено в клиенте. Ждём: terrain да/нет + `[NODISCARD]` в логе.

## 2026-09-06 — black terrain: это свет (факел-тест), [LIGHTMAP] probe (bak-20260906-2146)

### Находка

- Юзер: геометрия на месте, текстуры + альфа (листва/стекло) корректны, но ВСЁ чёрное;
  факел света не даёт. Диффуз жив, мёртв LIGHT (ни скайлайт, ни блоклайт).
- Цепочка lmCoord проверена статически: атрибут `iris_LightCoord` забинден
  (Overrides:176), матрица константна и корректна (`(x+8)/256`,
  `BuiltinReplacementUniforms:21`), сэмплер `lightmap`→unit 1 external-inherit,
  `enableLightmap()` вокруг слоёв есть (ваниль + Relictium-overwrite),
  `updateLightmap` гейтится флагом из `updateTorchFlicker` (per-frame, ваниль).
- Commit 5470a505e: TEMPORARY `[LIGHTMAP]` — avg brightness текстуры на юните 1
  в момент сетапа (1KB readback, throttled, active unit восстанавливается).
  Kill: avg~=0 (текстура чёрная → update/stale) vs avg>0 (контент жив → lmCoord).

### Статус

`compiled only` → deployed 2026-09-06 21:46 (bak-20260906-2146 → active).
НЕ проверено в клиенте. Ждём: `[LIGHTMAP] avg` + ответы: мобы/рука освещены?
ночью один факел — хоть что-то?

## 2026-09-06 — прямое противоречие локаций: создание 7 vs draw -1 (lifecycle!)

### Находка (источник: log-probe; один и тот же хендл 16 в одной сессии)

- `[CHUNKLOC]` (ctor): terrain `mvLoc=7` (валидна). `[UNIVALS]` (setup, bound=16):
  `mvLoc=-1` для `iris_ModelViewMatrix` на забинденной программе 16.
- Один GL-хендл не может давать разные локации одного юниформа без перелинковки
  или delete+recycle. Вывод: генерации программ churn'ятся через релоады/pack
  switches (5-7 за сессию), и пробы разных поколений смешиваются; часть чтений —
  про stale/recycled-объекты. Все прошлые "константные" вердикты по хендлам
  (16/19 vs 153/155) — под вопросом как межпоколенческие.
- Следствие для охоты: нужен ЧИСТЫЙ прогон (один пак, без R, без свитчей, свежий
  процесс) — только там хендлы однозначны. Плюс это же объясняет часть
  "плавающих" симптомов между сессиями.

## 2026-09-06 — сессия 22:17 слишком короткая: мир не загружен, проб тихо

### Находка

- Лог 15294 строк, 22:17:01–22:17:43 (42 секунды): запуск → шейдерпак → init звуков →
  конец. Мир не загружен, рендера террейна не было — поэтому молчат ВСЕ пробы
  (`[LIGHTMAP]`/`[NODISCARD]`/`[SOLIDSTATE]` — им всем нужен живой рендер).
- Урок для протокола: требовать сессию с миром (вход + 3–5 минут игры), иначе
  "тишина проб" читается как данные, хотя это отсутствие данных.

## 2026-09-06 — аудит аллокаций: что реально жрёт память (по требованию юзера)

### Замерено чтением кода (не предположения)

- `debugDepthCoverage`: `float[W*H]` = 2560×1372 ≈ **14MB heap** + full-frame readback
  stall, каждые 300 кадров (~5–30с). Самая тяжёлая наша аллокация — но РАЗОВАЯ
  (GC-able, не leak).
- `debugReadback`/`debugDepthReadback`: 1×1 пиксель (байты), пренебрежимо.
- Пробы `[MVVALS]`/`[SOLIDSTATE]`/`[COMPPASS]`/`[SKYSUN]`/`[LIGHTMAP]`: 16–64B
  direct + инты, под троттлом; все static-контейнеры bounded
  (`Probe.LAST` ~25 тегов, `loggedProgNames` — единицы программ, счётчики).
- Реликтиум-пробы: 64B readback + CPU-дампы команд. `uniformBytes=32768` константа.
- Куча в момент смерти: 6.1/7.3 из 20G — Java heap НЕ заполнен. Факт.
- Вывод: unbounded-накопления в нашем коде НЕТ; есть периодические тяжёлые
  аллокации (14MB) + обычное давление чанков/шейдеров на старте. Для падения
  древнего G1 (hs_err выше) триггера в виде всплеска достаточно — виновник-класс
  остаётся JVM 8u51, не конкретный аллокатор. Task-manager-RAM ≠ leak: JVM с
  -Xmx20G законно занимает гигабайты (куча + direct + метаспейс + код).
- Активен 1912 по требованию юзера (там нет только `[LIGHTMAP]`-килобайта).

## 2026-09-06 — rollback A/B: 1912 грузится, 2146 падал — аудит механизма

### Находка

- Факт: на откаченном 1912 игра стартует сразу; падение было на 2146. Принято.
- НО дельта 1912→2146 — это ровно один блок `[LIGHTMAP]`-пробы в `setup()`:
  2× glGetInteger + смена юнита туда-обратно + (если забиндено) 1KB alloc +
  glGetTexImage + суммирование + лог, всё под first-sighting/%300 гейтом.
  Механизм фатальности отсутствует в принципе: нативные вызовы — те же GL-вызовы,
  что везде; худший исход — флаг GL-ошибки или микросекундный сталл. Фатальный
  поток (ConcurrentGCThread) игрового кода не исполняет вообще.
- Конфаунд неустраним одной парой запусков: G1-гонка интермиттентна (протокол
  требовал 2–3 старта; один чистый старт не осуждает и не оправдывает).
- Честный решающий тест — на выбор юзера: (а) ещё по 2 старта каждого билда;
  (б) переход на Zulu (убирает багованный G1 целиком — спор гаснет сам, пробы целы).
  Активен 1912 до вердикта.

## 2026-09-06 — startup-"crash": это баг JVM, не leak и не билд (hs_err разбор)

### Находка (источник: `G:\Minecraft\game\home\Forge 1.12.2\hs_err_pid15736.log`, 34 строки)

- `Internal Error (gc_implementation/g1/survRateGroup.hpp:81), guarantee(seq != NULL)`
  в потоке `ConcurrentGCThread` — упала САМА сборка мусора G1, не игра и не мод
  (в стеке только `jvm.dll`, игрового кода нет в принципе — concurrent-поток GC).
- JRE игры: **Oracle 1.8.0_51-b16 (2015 год)**, а не Zulu для сборки. G1 в ранних 8u
  печально известен такими падениями; куча 20 ГБ + аллокационный всплеск на старте
  (компиляция шейдеров, прогрев чанков) = классический триггер.
- Краш-репорта Minecraft нет именно поэтому: JVM умерла целиком, репорт писать некому.
  Наши direct-буферы — максимум триггер давлением, не причина (давление создаст и ванилла).
- Теория "утечка памяти в пробах": `DEAD` как причина данного падения (heap 6.1/7.3G
  из 20G, OOM-строк нет). Долгосрочный native-прессинг direct-буферов при редком GC
  остаётся реальным, но это другая (медленная) история — лечится тем же фиксом ниже.

### Фикс (окружение, не код — ничего не деплою)

1. Лаунчер → `N:\Programs\Java_8_ZULU\bin\javaw.exe` (современная 8, G1 починен).
2. `-Xmx6G` (8G максимум). 20G на багованном G1 — просьба о повторе.

## 2026-09-06 — LWJGL2/cupboard notes: no glGetUniformfv + closed-box verdict

### Находка

- В LWJGL 2.9.4 НЕТ `glGetUniformfv` векторно-матричных геттеров (только скалярные
  `glGetUniformf/i`) — первая версия `[UNIVALS]` не скомпилировалась; переписана на
  locations + args бэкенда (bak-20260906-0033, commit 05cd0f394).
- Closed-box тест юзера (со всех сторон окружён террейном, всё равно void, no red):
  убивает far/frustum/loading/discard-adjacent классы разом. Остаток: clip-all,
  пустые ranges beyond-first, FBO/viewport в момент draw, VBO-слоты в момент draw.

## 2026-09-06 — reconciled design RETRACTED: line 454 reads the shared uniform

### Разбор (чистая математика, без новых данных)

- Примирённый дизайн (rotation-only global + TRUE локально в sodium) НЕСОСТОЯТЕЛЕН:
  строка 454 `gl_Position = proj * gbufferModelView * position` читает SHARED
  `gbufferModelView`-uniform (rotation-only при флаге false) — т.е. при любом
  локальном фиксе сдвиг `-R*C` возвращается в финальном умножении. Единственная
  консистентная архитектура — глобально-true (флаг TRUE, как в 2343).
- Побочно это хоронит и "translucent работает": его видимое содержимое —
  entities/water/vanilla-остатки в 4th-pass сэмплах, не solid-программа. Сплит
  SOLID-vs-TRANSLUCENT как феномен двух программ, скорее всего, мнимый: solid —
  единственное, что честно меряем.
- Честная инвентаризация остатка (если 2343 покажет void): draw-time FBO/viewport
  (DRAWSNAP видит только границы), ranges beyond-first (невидимы с нашей стороны),
  VAO-слоты 5/7/8 в момент draw, frustum-culling сабмитта (drawCount мал в свежих
  сессиях: 0→16 против 400+ раньше — возможно, чанки просто не сабмиттятся!).

## 2026-09-05 — Relictium: разбор коммита rebuild_all + всех модов (вердикт: чисто)

### Находка (источники: `git show --stat 9ee85bd`, `git diff HEAD`, чтение файлов)

- `9ee85bd rebuild all` (+1052/−100, 36 файлов) — это ВЕСЬ Oculus-compat слой, а не
  правка поведения: `IShaderPipeline`+`ShaderPipelineManager` (интерфейс, в который
  втыкается Oculus), extended uniforms в `ChunkProgram` (`uModelViewMatrix` и др. —
  грузятся из `GameRendererContext` ← `ActiveRenderInfo`, корректный источник),
  `GameRendererContext` (flip-паттерны корректны: NIO-put двигает позицию, flip нужен —
  в отличие от нативных GL-записей), vertex-форматы, `MixinWorldRenderer` per-layer
  бинд атласа. Без этого коммита шейдеры вообще не подключаются.
- Незакоммиченные моды (рабочее дерево): parity-hunk в `begin()` (bind+setup при
  активном пайплайне) — **REQUIRED**: без него при активном пайплайне НЕ биндится
  вообще никакая программа (ранний return), draws шли бы со stale-программой;
  `uCameraPosition` Y-фикс (в базе баг `eyeHeight` без `posY` — фикс корректен);
  PBR-disable (benign — иначе была бы ошибка компиляции/линковки, их нет);
  пробы multidraw (read-only + save/restore active unit + try/catch — benign).
- "До коммитов всё работало" = shader-OFF реальность (там parity-hunk не нужен,
  путь побайтово upstream Sodium). Вывод: Relictium оправдан ЦЕЛИКОМ (коммит +
  дерево); баг — 100% Oculus-side. Не откатывать ничего.

## 2026-09-05 — Relictium review + WAVING-fork + red patches explained

### Находка

- **Правки юзера в Relictium — benign + required:** parity-hunk (bind+setup при
  активном пайплайне — БЕЗ него override вообще не биндится), `uCameraPosition`
  Y-фикс (корректен), PBR-disable (benign), пробы (read-only). "До коммитов всё
  работало" = shader-OFF реальность (там parity-hunk не нужен). НЕ откатывать.
- **Red patches на revert-сборке ОБЪЯСНЕНЫ:** rotation-only V сдвигает мир на `-R*C`
  (сотни блоков) — видимые красные участки = ДАЛЬНИЙ terrain, сдвинутый в кадр.
  Геометрия/VBO/ranges/FBO/программа/draws — работают (доказано красным).
  Nearby void + far red = консистентно со сдвигом, не с отсутствием геометрии.
- **WAVING-FORK (решающее чтение `program/gbuffers_terrain.glsl:421-436`):**
  пак имеет ДВА пути: `WAVING_ANYTHING_TERRAIN` → explicit chain
  (`gbufferModelViewInverse × iris_ModelViewMatrix`, затем `proj × gbufferModelView`,
  нужен TRUE capture) vs `#else` → `ftransform()` → `u_ModelViewProjectionMatrix`
  из Relictium/GameRendererContext (корректен ВСЕГДА, от capture не зависит).
  Patched 105 содержит `DoWave` → у юзера WAVING определён (активный путь — explicit).
- **Two-window root:** stale-small main framebuffer (resize race, vanilla-origin —
  поэтому "даже на ванили"). Фикс — форсить framebuffer sync; queued (не terrain).
- **Entity shadows survey (без имплементации, по приоритету юзера):**
  `world0/shadow.vsh` → `program/shadow.glsl`: `mat=mc_Entity` (211,257),
  `position = shadowModelViewInverse × shadowProjectionInverse × ftransform()` (259),
  `gl_Position = shadowProjection × shadowModelView × position` (298) + distort
  (`xy/=distortFactor`, `z*=0.2`, 300-303); fragment `DoNaturalShadowCalculation`
  + shadowcolor-буферы. Наш binder уже гоняет entities через это; pixelized-стиль
  и culling — отдельным срезом после terrain.

## Протокол двух опытов (без сборок!)

- **EXP-A (текущий 2112):** выключить ВЕСЬ WAVING (foliage/leaves/water/lava/lily/rain)
  → пак пойдёт `#else`-путём через Relictium-MVP. Terrain появился = весь остаток
  цепочки (VBO/ranges/FBO/discard) оправдан, виноват только explicit-chain/matrix.
- **EXP-B:** заменить jar на `oculus-mc1.12.2-0.1.jar.bak-20260905-1743` (лежит в mods),
  рестарт, WAVING ON → красный terrain ПОД НОГАМИ = true-capture верен (дальше revert
  red-флага → текстуры); void = смотреть лог, не гадать.

## 2026-09-05 — handle-противоречие: override 16/19 vs bound 153/155

### Разбор (источники: Relictium GlProgram/GlObject/ChunkRenderShaderBackend)

- `GlProgram.handle()` = настоящий GL id (`glCreateProgram` → factory → `setHandle`;
  используется в `glUseProgram/glDeleteProgram/glGetUniformLocation`). Т.е.
  `[TERRAIN PROG] handle=16/19` и `curProg=153/155` — РАЗНЫЕ GL-программы. Чья 153 —
  неизвестно (id-археология ненадёжна: 7 релоадов = удаления+реюз).
- Порядок в `ChunkRenderShaderBackend.begin`: bind(activeProgram) → setup() — т.е. в
  `setup()` бинд обязан совпадать. Проверка в лоб: `[SOLIDSTATE]` теперь логирует
  `bound=CURRENT_PROGRAM` vs `self=this.handle()`.
- Kill: `bound!=self` = аплоады уходят в чужую программу (дефолтная zero-матрица в
  нашей → clip всего); `bound==self` = биндинг чист, искать дальше.

## 2026-09-05 — [SOLIDSTATE] bind self-check (bak-20260905-1951, commit 56da50072)

### Статус

`compiled only` → deployed 2026-09-05 19:51 (bak-20260905-1951 → active).
НЕ проверено в клиенте. Ждём: `[SOLIDSTATE] bound= vs self=` по программам.

## 2026-09-05 — ENTPHASE verdict: no SKY-stuck (bak-20260905-2049 session)

### Находка (источник: log-probe сессии 20:50–20:54; 2049 подтверждён — ENTPHASE fires)

- Фазы на immediate draws: `NONE prog=0` (подавляющее большинство — fixed-function),
  `CUSTOM_SKY prog=146`, `CLOUDS prog=137`, `PARTICLES prog=30`, `NONE prog=140/34/122`
  (entity-программы?). `SKY`, `TERRAIN_*`, `WEATHER`, entity-фаз — ни разу.
  Phase-stuck theory: `DEAD`. Entities рисуются либо fixed-function (ванильная
  текстура — корректно), либо своими программами — но НЕ небом.
- Остаток по mob-sky: deferred-классификация по depth (нет depth у моба/частицы →
  шейдер считает пиксел небом) либо sampler-unit в entity-самплерах. Нужен скриншот
  (текстура vs освещение) + привязка к R (свежая загрузка vs после релоада).
- Terrain без изменений: center black, ground видит небо (HDR!), 4th-pass малые frac.
  `[DRAWSNAP]` брекеты sane. Red-пикселей нет (DEBUG_SOLID_RED активен — геометрия
  по-прежнему не доходит до растеризатора ни в каком виде).
- Сессия без R-релоадов (только pack switches) — spider-bloom остаётся reload-only.

### Статус

`verified 2026-09-05` (лог). Дальше: скриншот mob-sky + west-stretch; те же вопросы.

## 2026-09-05 — misrouting probe + ответы на вопросы юзера (bak-20260905-2256)

### Что сделано (`compiled only`, `unverified` в клиенте)

- `[SOLIDSTATE]` + `fb` (DRAW FBO в момент сетапа) + `vp` (viewport): draws идут
  позже без ребинда, так что это и есть draw target. Ожидается gbuffer FBO
  (318-ish) + полный вьюпорт. FBO 0 / нулевой вьюпорт = дивертер найден.
- Ответы: (1) билд на диске = `bak-20260905-2256` (mtime совпадает, `compiled only`
  сборки не врёт после clean); (2) red-флаг всё ещё ON специально — уберу только
  после первого красного/текстурного террейна; (3) two-window investigation:
  stale-small main fb объясняет и ваниллу (bindFramebuffer ставит viewport по fb).

### Статус

`compiled only` → deployed (bak-20260905-2256 → active).
НЕ проверено в клиенте. Ждём: `[SOLIDSTATE] fb/vp` + terrain/red/depth.

## 2026-09-08 — Короткая сессия 19:35–19:37: данных нет + BUILDSTAMP (bak-20260908-1952)

### Находка (источник: log-probe сессии 19:35:07–19:37:10, ~2 мин)

- Сессия — только стартап (конец на SoundManager init), мира нет: все draw-зонды
  молчат по дизайну. `[FORKCLIP] applied 4x` = создания SOLID-вершинников при
  стартап-ресурсах; `[NODISCARD] 0x` + `[DEBUGRED] 0x` (ожидаемо, флаги прежние).
- Комбинация FORKCLIP-есть/NODISCARD-нет пингует билд окна 0043–1746 (до NODISCARD),
  т.е. сессия шла на несвежем жаре — урок: идентификация билда по mtime ненадёжна.
- Инструмент чинить раньше кода (AGENTS.md): добавлен `[BUILDSTAMP]` — one-shot
  static-init лог в `IrisChunkProgramOverrides` (`forkclip/solidred/nodiscard`),
  конец путаницы «какой билд запущен». `implemented` в дереве, задеплоен ниже.

### Статус

`compiled only` → deployed 2026-09-08 19:52 (active, reobf).
НЕ проверено в клиенте. Ждём: `[BUILDSTAMP]` в логе + 3–5 мин в мире для
`[NODISCARD]/[LIGHTMAP]/[SOLIDSTATE]/DEPTHCOV`.

## 2026-09-08 — Краш 19:56: убил зонд, не код (LIGHTMAP DEAD)

### Находка (источник: log-probe сессии 19:55:18–19:56:12 + чтение кода)

- Краш нативный, не Java: `latest.log` (14574 строк) обрывается mid-frame строкой
  `[MVVALS]`, без `Minecraft Crash`/exception; `crash-reports/` новее 2026-09-02
  нет; `hs_err` сегодняшних нет; `err=` в логе нет.
- Подтверждено правильным: `[BUILDSTAMP] forkclip=true ... nodiscard=true`,
  жары корректные (`oculus-mc1.12.2-0.1.jar`, `relictium-1.2.0.jar`, без -dev/-all),
  пак `ComplementaryUnbound_r5.2.2.zip`; `[FORKCLIP]/[NODISCARD] applied` по 2x;
  `[PACKCFG] sun=true moon=true shadowEntities=false shadowPlayer=true
  shadowBlockEntities=false shadowDist=256.0` (2x, константа).
- `[SOLIDSTATE]` 1x: `bound=16 self=16 fb=318 vp=2560x1372 tex0=10 tex1=14`,
  depth/cull textbook → биндинг чист, таргет — gbuffer FBO.
- `[MVVALS]` 1x: `mvT=(8.5,-66.62,8.5) cam=(8.5,66.62,...)` → TRUECAP жив
  (трансляция = −R·C по модулю). НЕ стреляли: `[COMPPASS]/[UNIVALS]/[LIGHTMAP]/
  [TERRAIN FB]/DEPTHCOV/[DEBUGRED]`.
- Механизм краша — чтение кода `IrisChunkProgram.setup()`: порядок
  SOLIDSTATE→MVVALS→LIGHTMAP→UNIVALS; лог кончается ровно после MVVALS =
  смерть внутри LIGHTMAP. Зонд восстанавливал active unit ДО `glGetTexImage`,
  т.е. читал текстуру юнита 0 (атлас, мегабайты) в буфер 1КБ → переполнение
  нативной кучи → мгновенный аборт. Двойной баг: не тот юнит + буфер без замера
  через `glGetTexLevelParameteri`. ФИКС: блок LIGHTMAP удалён (деплоен ниже),
  вопрос content-vs-sampling снова ОТКРЫТ.
- `launcher.log` не существует (проверено `**/*.log` под `G:\Minecraft`);
  `game/logs/latest.log` — чужой NeoForge 1.21.1 от марта, не этот тест.

### Статус

`DEAD [LIGHTMAP]-readback` (зонд-убийца, не код пайплайна). `compiled only` →
deployed 2026-09-08 20:06 (active, reobf, без LIGHTMAP).
НЕ проверено в клиенте. Ждём: отсутствие краша + `[NODISCARD]` +
`[SOLIDSTATE]/[UNIVALS]` в мире.

## 2026-09-08 — Жалобы «небо тянется» + «мобы цветом неба»: туман exonerated, нужен скриншот

### Проверено (источники: чтение кода порта + патченные шейдеры + mc-source + iris-ref)

- Туманный конвейер пака полностью жив на наших uniform — гипотеза
  «сломанный туман порта красит даль в небо» **DEAD** по трём пунктам:
  (1) `far` = RD×16, совпадает с upstream (`CameraUniforms.java:27`,
  iris-ref modern `CameraUniforms.java:27`, `getRenderDistanceInBlocks`, без SQRT_2);
  (2) `renderDistance` — не uniform, а алиас `float renderDistance = far;`
  в шапке КАЖДОГО патченного шейдера (строка 106, напр. `001_deferred1.fsh:106`);
  (3) `fogStart/End/Density/Mode` — из живого GL-состояния через
  `GlStateManagerAccessor.getFOG()` + `MixinGlStateManager`-слушатели
  (`FogUniforms.java:15-40`); `lViewPos` композит восстанавливает нашим
  `gbufferProjectionInverse` (самосогласованно, `002_composite.fsh:614-616`).
- Следствие: дальний wash в небо идёт формулами САМОГО пака
  (`DoAtmosphericFog`: при 100 блоках днём ~63% к небу; `DoBorderFog`:
  на `renderDistance` ~95% к небу) — это фирменный aerial perspective
  Complementary, а не баг порта. Стал виден только после NODISCARD (до этого
  террейн был void). Kill-тест: скриншот — плавный градиент с дистанцией =
  норма; резкая граница / мобы в небе на 20 блоках = баг.
- Небо ваниллы origin-locked ±384, за игроком по XZ НЕ ходит (mc-source,
  `RenderGlobal.renderSky:1302`, только Y-сдвиги :1464/:1518) — перспективные
  искажения купола при уходе от origin есть и на OptiFine. Наш sky-код —
  только phase-переключения (`MixinLevelRenderer:191-230`), своей геометрии нет.
  Kill-тест stretches: скриншот + F3-координаты + дальность прорисовки.
- Подтверждённый, но НЕ связанный баг (в очередь, не в этот срез):
  `CapturedRenderingState.setFogColor` НЕ вызывается нигде → uniform `fogColor`
  = чёрный во всех программах. Бьёт только по `DoLavaFog` (`001:556`,
  `fogColor*5`), `DoPowderSnowFog` (`001:563`), `underwaterColorM1`
  (`001:130`, `pow(fogColor)` → чёрная подводная тонировка) и глазу-в-лаве
  (`002:640`). Чинится инжектом после `EntityRenderer.setupFogColor` —
  отдельным срезом со своей проверкой.
- Пак объявляет `cameraPositionFract/Int`, `previousCameraPosition*`,
  `eyeBrightnessM` — порт НЕ даёт Fract/Int (только `cameraPosition`,
  `previousCameraPosition`, `eyeBrightnessM` через `HardcodedCustomUniforms:56`).
  Даёт субблочную неточность, НЕ wash в небо. В очередь после скриншота.

### Статус

`unverified` (обе жалобы ждут скриншот). Запрошено у юзера: скриншот + F3
(координаты, куда смотрит) + render distance + что именно тянется
(градиент/солнце/облака/горизонт) + градиент vs резкая граница у мобов.

## 2026-09-08 — ROOT CAUSE чёрного террейна: двойной lightmap-трансформ (FIX DEPLOYED)

### Цепочка (источники: код обоих деревьев + патченный шейдер, без догадок)

- F3-скрин: день, sky-light 15, XYZ (-134,76,72) — ближний террейн ЧЁРНЫЙ,
  дальний освещён, свинья освещена. Направление-зависимо (к солнцу — ярко +
  glare на скрине 2, от солнца — black). Не туман (туман даёт wash, не black).
- Relictium запекает ФИНАЛЬНЫЕ lightmap-UV в VAO:
  `ModelVertexUtil.encodeLightMapTexCoord` → `(sl*256+2048)/65535` ∈
  [0.031..0.969]; свои шейдеры сэмплят `u_LightTex` напрямую
  (`chunk_gl20.f.glsl:40`, `v_LightCoord = a_LightCoord`, без матрицы).
- Наш sodium-вершинник (пак, `105:154-157`):
  `lmCoord = clamp(((iris_LightmapTextureMatrix * iris_LightTexCoord).xy
  - 0.03125) * 1.06667, 0, 1)`, где матрица из `BuiltinReplacementUniforms`
  = (v+8)/256. Бакед [0.03..0.97] → (v+8)/256 → ≡0.031..0.035 → пак маппит в
  **lmcoord=(0,0)**: нет sky-ambient, нет факелов. Террейн освещён ТОЛЬКО
  прямым солнцем. Entities идут immediate-путём с сырыми координатами — целы.
- Гипотезы normal-space/shadow/inverted-shadow: DEAD за ненадобностью, вопрос
  «позиция vs направление» снят (направление; «нули» — совпадение ракурса).
- ФИКС: `BuiltinReplacementUniforms.lightmapTextureMatrix` → IDENTITY
  (корректная «замена» для преднормализованных атрибутов). Касается только
  шейдеров, объявляющих этот UNIFORM (sodium-путь); пак объявляет свои
  локальные константы — не тронут. Вода/тень sodium — те же VAO-входы,
  фикс покрывает и их.

### Статус

`implemented` → deployed 2026-09-08 21:05 (active, reobf). `unverified` в
клиенте. Kill: (1) днём террейн освещён ВО ВСЕХ направлениях; (2) факел ночью
светит по террейну (lmcoord.x); (3) F3-ракурс от солнца не чёрный. Провал (1) →
пивот на shadow/normal-ветки (открыты, см. handoff).

## 2026-09-08 — Высотный туман: «круг текстур» и «небо за наклоном» могут быть нормой

### Расчёт (источник: формулы пака `001:520-534`, числа юзера y=121–132)

- `DoAtmosphericFog`: fog = 1−exp(−(lViewPos×0.001)²×lViewPos×renDisFactor).
  С y=130 земля под ногами на slant 130м: (0.13)²×130 ≈ 2.2 → fog ≈ 0.89
  (89% в небо). Slant 60м → ~20%. Т.е. с высоты виден «круг текстур»
  радиусом ~60м под игроком, дальше — pale wash. Круг ХОДИТ ЗА ИГРОКОМ
  (slant от камеры, не от origin) — нормально для пака.
- «Небо привязано к наклону»: граница небо/затуманенная земля (горизонт)
  едет с pitch — нормальное поведение горизонта, не баг.
- НО: чёрная полоса у горизонта (скрин 21:07) туманом НЕ объясняется
  (на 300м+ fog≈1 → pale, не black). Чёрное вблизи = мёртвый ambient
  (старый билд) ИЛИ тень. Дискриминатор — только штампованный билд:
  скрины 21:05–21:06 почти наверняка старая сессия (деплой 21:05:33).
- Протокол вердикта: свежий рестарт после 21:11 → `[BUILDSTAMP]` с
  `lmmat=identity` → ТА ЖЕ точка/ракурс с земли (y~70, не 130) → скрин.
  Открыто: круг ходит за игроком (норма) vs прибит к origin (баг чанков).

## 2026-09-08 — Блок в 5 метрах цвета неба: все дистанционные теории DEAD

### Факт (источник: F3-скрин 21:26, (-218,65,42), земля, Taiga)

- `Looking at: -223 65 41` (трава, 5 блоков) — весь кадр pale wash, текстур
  НЕТ вообще. Туман/тени/far на 5 блоках невозможны → дело не в свете, а в
  геометрии: чанки вокруг игрока не рисуются (или рисуются мимо), рейкаст при
  этом в блоки упирается. C: 741/10000 секций при этом «рендерится» — draw
  идут, пикселей нет (мимо фрустума / clipped).
- У нулей текстуры есть, на -218 нет → граница между. Кандидаты: stale
  `iris_ModelOffset` (сдвиг всей геометрии на ~200 блоков → мимо экрана),
  фрустум-каллер со stale-камерой у origin, чанки Relictium (ваниль не
  проверялась НИ РАЗУ — юзер всегда с паком).
- Дискриминатор без сборки (запрошен у юзера): выключить пак (Shaders → None)
  на -218. Террейн появился = баг нашего draw/cull-пути; всё равно небо =
  Relictium/мир, не порт. Второе: вернуться к нулям пешком, заметить границу.

## 2026-09-08 — Сверка математики с 1.16+ и контрактом OptiFine (по запросу юзера)

### Источники: modern Iris (`I:\MINECRAFT_MODS\Iris`) через iris-ref + доки через port-docs

1. Sodium-матрицы: modern — захваченные камерные (`MixinLevelRenderer:126`,
   `MatrixUniforms:21`, normal = invert+transpose того же захвата
   `IrisInternalUniforms:58-60`), без локального синтеза; у нас — локальный
   синтез −R·C + FORKCLIP-обход (mvLoc=−1). DEVIATION (позиции стоят на FORK,
   нормали на локальной V — две разные V в одном шейдере).
2. Light: modern sodium VAO — RAW 0..240 (`XHFPTerrainVertex:83-86`,
   `CommonUniforms:315-318 *16`) + матрица (v+8)/256 (`BuiltinReplace:12`,
   offset 0.03125) = ОДИН трансформ. НО modern DH-путь — преднормализованные
   входы + `mat4(1.0)` (`DHTerrainTransformer:135,23-24`). Наш Relictium VAO —
   baked (как DH!) → наш identity = контракт modern-DH, НЕ хак. DEVIATION
   только в кодировке VAO (baked vs raw), фикс валидирован прецедентом.
   Вердикт in-client всё ещё pending (штампованный рестарт).
3. cameraPosition: modern — shifted tracker + Fract/Int от UNSHIFTED
   (`CameraUniforms:28,31-34,42-52`); у нас tracker-only, Fract/Int нет.
   DEVIATION → пак теряет субблочную точность (Complementary их объявляет).
   В очередь (нужны 1.12.2-эквиваленты через mc-source).
4. gbuffer scope: modern — ОДИН захват на renderLevel HEAD (`:126-127`),
   sky-хендлеры (`:211-224`) только переключают фазу; у нас — захват pre-sky
   (far×2) + перезахваты post-sky (far×SQRT2) + TRUECAP-микс. DEVIATION —
   композит с одним inverse живёт в несогласии с половиной пикселей.
5. Shadow terrain: modern рисует (`ShadowRenderer:508-512`, opaque terrain
   перед entities); у нас Phase B нет. DEVIATION известная.
6. Far: modern `MixinTweakFarPlane` DISABLED, при жизни УЖИМАЕТ (4x→RD+1024
   под OptiFine, `:34-36,54-58`), никогда не удваивает; у нас far×2
   изобретён и тянет за собой весь juggling из (4). Кандидат на удаление
   отдельным срезом (риск: вернётся клиппинг купола 384 vs far 271).

## 2026-09-08 — Сессия 21:34: фикс в игре, террейн-призраки, следующий слой (adder)

### Факты (источник: log-probe сессии 21:33:38–21:35:39 + патченный композит)

- `[BUILDSTAMP] ... lmmat=identity` В ИГРЕ. Пайплайн свежий (создан 21:34:11,
  без R). FBO complete (0x8cd5), depth пишется (DEPTHCOV до 0.92), жары
  корректные, краша нет. И всё равно pale-призраки на том же месте. Вывод:
  чёрный слой (ambient) ушёл, поверх лежит следующий — ADDER (на траве в 5м
  дистанционные эффекты ≈0, а wash 100% → что-то ПРИБАВЛЯЕТ белое).
- Prime suspect — VL-feedback: `002_composite.vsh:336`
  `vlFactor = texelFetch(colortex4, lastTexel).r`, пишет `001:834`; сломанный
  feedback + наша shadowmap без террейна (Phase B нет → нет окклюзии) =
  полный inscatter поверх всего. Kill: выкл Volumetric Lighting → wash ушёл.
- Second: Bloom-вуаль (`GetBloomFog`, `002:344-355`). Kill: выкл Bloom → ушёл.
- Заметки: COMPPASS после переключения `0:1281` (был 1282); TERRAIN FB
  pre-toggle colortex0Main==attached (80), post-toggle Main=57 vs attached=58
  (Alt=58) — сверить при следующем срезе; WARN x12 о `u_ModelViewMatrix...`
  в `relictium:chunk_shader` в момент disable (их бэкенд, не наш путь).
- Протокол юзеру: та же точка, static cam, VL OFF → скрин → VL ON, Bloom OFF
  → скрин. Ноль кода, двусторонние киллы.

## 2026-09-08 — Стартап-краш 22:43: @Shadow без refmap (моя вина, FIX DEPLOYED)

### Факт (источник: log-probe crash-2026-09-08_22.43.59-client.txt)

- `MixinApplyError: MixinEntityRenderer_FogColor FAILED during APPLY`:
  `@Shadow field fogColorRed was not located in ...EntityRenderer. Using
  refmap vintagium.mixins.refmap.json`. Игра умерла на `Initializing game`,
  до мира (сессия 22:43:48–22:43:59, BUILDSTAMP не стрелял).
- Корень: `remap = false` не даёт AP записей MCP→SRG для @Shadow-ПОЛЕЙ
  (моё допущение «FML adapter resolves» верно для методов/таргетов, НЕ для
  полей — опровергнуто крашем). Фикс: `remap = true` + class-ссылка (как
  accessor-миксины). Проверка: refmap содержит `setupFogColor→func_191514_d`
  и `fogColorRed/Green/Blue→field_175080_Q/field_175082_R/field_175081_S`.
- Урок в AGENTS-терминах: новый миксин с @Shadow = сначала проверка refmap
  в `build/tmp/mixins/`, потом деплой. Зелёная сборка молчала (AP warning
  для моего миксина НЕ было — но и записей не было; отсутствие warning ≠
  наличие mapping).
- Побочное объяснение пункта 4 юзера (лава/факелы не светят): RED-билд
  short-circuit'ит фрагмент ДО освещения — на RED-сборке света быть и не
  могло. Ретест пункта 4 только на не-красном билде.
- Статус: `implemented` → deployed 2026-09-08 22:56. `unverified` (нужен
  запуск: игра стартует → мир → штамп).

## 2026-09-08 — Полный анализ без кода: пункты 1-4 разбираются по свежести билдов

### Факты чтения (без изменения кода)

- BSL-вершинник (`BSL/program/gbuffers_terrain.glsl:476-479`):
  `lmCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy` → после трансформера
  ТО ЖЕ, что Compl-105 (identity × baked). Входы идентичны => BSL x == Compl x.
  BSL-факел работает => x > 0 => атрибут ПИТАЕТСЯ, матрица ДОЕЗЖАЕТ.
  Следствие: пункт 4 на identity-сборках должен быть ЗАКРЫТ; наблюдения пункта
  4 — со старых билдов (до-identity lmcoord=0; RED short-circuit; post-R
  roulette 23:03). Ретест только на 22:56.
- Сущности fullbright-константа (`009/010:136` (240,240)) — свет мобов не
  показатель ни для чего (ретракция).
- Купол ±384 + чёрный clear (до fogColor-захвата) = чёрные полосы вне купола;
  OptiFine те же дыры камуфлирует небесным clear. Захват deployed 22:56.
- Облака: плоскости 192/288, игрок 65–132 (grazing!); vanilla fancy ВКЛ (F3)
  + пак VL (pack `clouds=` не задан → DEFAULT → DOUBLE); pitch-down лучи мимо
  плоскостей. Проверка: Clouds OFF в Video Settings.
- Туман верифицирован живым; border-fog 95% на RD=192 — норма. Круг 150–200 ≈
  RD: прибит vs ходит — только walk-test с координатами.
- upVec: наш `[1]`-столбец vs форк/модерн `rotateY(-90°)*MV*(0,100,0)`
  (CelestialUniforms) — разные формулы; проверка: F3-time → предсказать солнце
  (GetSunVector `105:158-163`) → сравнить со скрином.

### План (код заморожен юзером; все проверки — игра+лог+чтение)

- Фаза 0: запустить 22:56 (краш чинен) → мир → штамп
  `forkclip=true solidred=false nodiscard=true lmmat=identity` → дальше.
- Фаза A (п.4): ночь + факел на землю + F3 → светит = ЗАКРЫТ; мертв = feed-баг
  (фиксировать: `createShader:202` слот vs формат VAO; частота ONCE).
- Фаза B (п.1-2): солнце-предсказание + Clouds OFF тумблер + camY (MVVALS).
- Фаза C (п.3): walk-test у нулей ↔ вдали, F3-координаты каждой точки.
- Фаза D: фиксы по исходам (указаны точно, НЕ применены до снятия заморозки).

## 2026-09-08 — BSL-handlight разоблачён; feed-баг изолирован (без кода)

### Факты чтения

- BSL `ApplyDynamicHandlight(lightmap, worldPos)` (`BSL/program,
  gbuffers_terrain.glsl:207`): BSL ДОСВЕЧИВАЕТ от руки/факела в шейдере сам,
  без lmcoord. «Факел работает, но жёстко до максимума» = почерк handlight
  (плоский радиус-буст без falloff), НЕ живого lmcoord. BSL НЕ доказывает feed;
  Compl/Sildurs (без handlight) показывают мертвый lmcoord честно.
- Итог изоляции: матрица ≡ форку (доказано числами), атрибут слота-3 —
  ЕДИНСТВЕННОЕ непроверенное звено. Ноль в слоте + identity = те же нули =
  мёртвый ambient/факел во всех читающих паках + чёрные ночи + чёрный антисол.
- Новый симптом (MAX + наведение рукой → эффекты теряют альфу; POTATO норма):
  свежак, не разобран. Подозреваемая область: depthtex1/depthtex2 + hand-копии
  (`copyPreHandDepth` тайминг) + translucent-пасс. Нужна пара POTATO-vs-MAX с
  одной точки + какие именно эффекты (вода? облака? VL? частицы?).
- «Купол наклоняется со мной»: складывается в dome-геометрию вне центра
  (ванилла-квады ±384, игрок вдали → grazing-перспектива; на OptiFine то же).
  Дискриминатор: встать в 0,0 → tilt ушёл = геометрия ваниллы, не баг порта;
  остался = upVec/capture → равнять на форк-формулу.
- Статус пунктов: п.4 = feed-тест (факел-ночь на 22:56); п.1-2 = origin-тест +
  Clouds OFF; п.3 = walk-test; альфа = POTATO/MAX-пара. Код заморожен.

## 2026-09-08 — Полный анализ по требованию (без изменения кода)

### A. Terrain-forward, entities-fullbright (ретракции!)

- Sodium-фрагмент террейна (`097:557,586-587`): `lmCoordM = lmCoord` →
  `DoLighting(..., lmCoordM, ...)` → `gl_FragData[0] = color`. Terrain
  Complementary — FORWARD-lit, свет зависит от вершинного lmcoord НАПРЯМУЮ.
- Entities/hand (`009/010_gbuffers_*.vsh:136`): `lmCoord = matrix*(240,240)`
  = КОНСТАНТА fullbright. Освещение мобов НЕ доказывает работу lightmap-пути
  (ретракция моего вывода от 20:10). Рука/факел-предмет светится всегда.
- Форк-контраст (iris-ref): форк VAO LIGHT raw 0..240 (`LIGHT@24 ...,false`,
  writer `light&0xFFFF`) + матрица (v+8)/256 = один трансформ; форк TEXSCALE
  1.0 (float UV); форк тень рисует TERRAIN (`renderShadowBlockLayer
  SOLID/CUTOUT + TRANSLUCENT`, depth copy) — у нас Phase B нет. Наш
  baked+identity численно ≡ форку (оба → [0..1] после pack-маппинга).
- Открыто по пункту 4: атрибут слот-3 питается? (identity+нули = те же нули).
  Без нового кода: torch-at-night на свежем рестарте без R (светит → весь
  тракт жив, пункт 4 ЗАКРЫТ; мертв → слот/матрица, чинить createShader:202 /
  частота ONCE).

### B. Небо/облака (пункты 1-2)

- upVec: наш `gbufferModelView[1]` (сырая колонка) vs форк/модерн полный
  трансформ `rotateY(-90°)*MV*(0,100,0)` (CelestialUniforms). Разные формулы —
  кандидат на пункт 1 (проверка: F3-time → предсказать солнце → сравнить).
- Облака: плоскости 192/288 (CLOUD_ALT1/2), игрок 65–132 (скользящая
  геометрия!); vanilla fancy clouds ВКЛ (F3) + пак VL-облака (pack `clouds=`
  в shaders.properties НЕ задан → DEFAULT → DOUBLE CLOUDS). Pitch-down:
  лучи мимо плоскостей (t<0) → смаз вниз; grazing → сингулярность в точке
  схода. Проверка без кода: Video Settings Clouds OFF → тот же ракурс.
- Купол ±384 origin-locked (ванилла+OptiFine так же); чёрные полосы =
  клиппинг + чёрный clear (fogColor-захват deployed 22:56).

### C. Круг/туман (пункт 3 + fog)

- Border fog при RD=192: 95% неба на 192м — НОРМА пака; круг 150–200 ≈ RD.
  Прибит к 0,0 или ходит за игроком — только walk-test (F3-координаты!).
- Fog-цепочка верифицирована живой (far, alias, GL uniforms, TRUE lViewPos);
  формулы: 30м≈3%, 100м≈63%. Туман — мессенджер, не баг (кроме clear color).
- Контаминации доказательств: RED short-circuit обходит свет (пункт 4 на RED
  невалиден); скрин 23:03 снят после R (roulette, visual-only) — слабый для
  steady-state. Протокол: свежий рестарт, без R, F3 в каждом скрине.

## 2026-09-10 — Ревизия материалов другого агента (.opencode/notes)

### Проверено чтением (код НЕ менялся, заморозка соблюдена)

- Патчи `fix-v-chain{,2}.patch` (дубликаты, содержимое идентично) — hunk #2
  (Mixin) НЕ ПРИМЕНИТСЯ: контекст ждёт текст «bloom is reload-roulette…»
  у строки 72, в дереве там другой текст у строки 48 (другая база агента).
  `git apply` упадёт атомарно. Hunk #1 контекстно plausibly совпадёт, но
  целиком патч не встанет — нужен ручной порт.
- `XHFPModelVertexType` (normalized=false, raw writer) — В НАШЕМ Relictium
  НЕ СУЩЕСТВУЕТ (grep: 0). Активен HFP (UNIVALS scales ≡ HFP 32/65536,
  1/32768; writer `encodeLightMapTexCoord` baked). lmCoord-раздел агента
  описывает форк/модерн-raw, НЕ наш тракт => его «(4) не lmCoord» НЕВАЛИДНО
  здесь. Identity-фикс стоит (≡ форку числами + DH-прецедент).
- V-конвенция агента — ВЕРНА для нашей кодировки (проверено собственной
  деривацией): вершины player-relative + TRUE-V дабл-сабстрактят C;
  rotation-only V + inverse + C пака = true world. Совпадает с форком
  (rotation-only live GL, без синтеза). Старое «TRUE matches upstream»
  (мой комментарий Mixin:40-46) — misapplied к 1.12.2; противоречие
  TRUECAP-vs-rotation в доках разрешается в пользу FALSE.
- Нюансы против таблицы агента: (1) upVec-столбец translation-independent,
  купол двигает ванилла-GL, не capture — tilt ≠ трансляция; (4) shadow-offset
  не убивает факелы (unshadowed emitters!) — пункт 4 остаётся feed-вопросом,
  V его не закрывает. V покрывает 1(частично: lightVec ~11°), 2(частично:
  wpos-drift), 3 (fog/shadow offset ~|C|).
- Change-list 1-5 (reload/statics/unit-коллизия): механизмы реальны
  (whitePixel :211, статика в destroyEverything, оба юнита =1), scope как план
  корректен, идут ПОСЛЕ V (порядок агента поддержан). П.6 (тень-атлас) честно
  помечен недоказанным + probe-first — поддержан. П.7 cleanup — после вердикта.

### Итоговая unified theory (без противоречий)

- П.1-3 (|C|-масштаб): баг V=TRUE → фикс FALSE (патч агента, нужен ручной
  порт + сборка + тест; заморозка пока ON).
- П.4 (факелы): feed/matrix, НЕЗАВИСИМ от V → torch-night на 22:56 решает.
- Reload-рулетка: статики/юниты (change-list) — отдельный срез после V.
- Чёрные полосы: fogColor-захват (deployed 22:56, unverified).
- Статус: `reviewed, not applied`. Статус сборки 22:56: в мире НЕ была
  (краш на старте с первой попытки) — первый тест: «стартует + штамп».

## 2026-09-10 — Сборка с чужими правками: V=FALSE + items 2-5 (23:28)

### Что в дереве (проверено diff)

- Скопировано юзером: V=FALSE (`MixinLevelRenderer:48`), синтез под флагом
  (`IrisChunkProgram`, staged+unstaged), items 2–5 (`Iris.java` +31,
  `MixinGlStateManager` 14 строк, `ShadowRenderingState` +11 resetDirectives),
  mixins.json +1. Identity-фикс ЦЕЛ (не тронут). require=1 НЕ применён
  (pending). Дубликаты патчей/entries безвредны.
- Сборка: `clean compileJava reobfJar` зелёная (~3.5 мин, только известные
  AP-warnings; `MixinEntityRenderer_FogColor` без mapping-warnings).
  Refmap содержит `setupFogColor→func_191514_d` + 3 поля (краш-фикс жив).
  Деплой active 23:28:40. По пути убит зависший GradleDaemon 8.5 (держал
  `build/rfg`, clean падал); лаунчер/игра не тронуты.

### Коррекции по итогам ревизии (в силе)

- XHFP — НАШ активный формат (не Relictium): LIGHT raw 0..240,
  normalized=false; writer сырые shorts. Ретракция: HFP-baked относится к их
  fallback, не к нам. Вопрос №2 search-01 ЗАКРЫТ статически (слоты 5-9 vs 0-4
  без коллизий, оба набора в формате и биндингах).
- Identity на XHFP-raw даёт БИНАРЬ (0|1) — кандидат №1 на revert (НЕ применён,
  ждёт torch-test). Оригинальная матрица на XHFP-raw корректна (≡ форку).
- Torch-dead на любой матрице => unfed slot (нули через всё дают 0).
  Trichotomy torch-night: smooth = HFP-мир (не наш); harsh-бинарь = XHFP +
  identity (revert); dead = feed-баг.
- Статус: `built 23:28, deployed, unverified`. Тест-протокол: штамп (ждём
  solidred=false + lmmat=identity) → V-прогон (небо/свет/даль) → 5×R → тени.

## 2026-09-10 — XHFP активен: инверсия identity + trichotomy факела (без кода)

### Факты чтения (дерево + Relictium)

- Активный формат — XHFP (`MixinSodiumWorldRenderer:25`,
  `DeferredWorldRenderingPipeline:1577`, writers): LIGHT@16 USHORT2
  `normalized=false`, writer сырые `light&0xFFFF` (0..240). Ретракция: мой
  grep по Relictium XHFP не нашёл, потому что XHFP — НАШ (`terrain_xhfp/`),
  не их. HFP (baked, normalized=true) — их fallback, не наш путь.
- Следствие: оригинальная матрица (v+8)/256 на XHFP-raw = ОДИН правильный
  трансформ (≡ форку). Мой identity на XHFP-raw даёт БИНАРЬ (0 | 1.0):
  всё lit→max без falloff (почерк «BSL harsh»!), dark→0. Identity НЕ отменяю
  сам (заморозка; изменения копирует юзер) — но фиксирую: кандидат №1 на
  revert после torch-теста.
- Torch-dead на ЛЮБОЙ матрице => слот unfed (нули): identity(0)=0,
  orig(0)=0.03→pack→0. BSL-handlight и entities-fullbright это маскируют.
- Trichotomy torch-night (ОДИН тест, всё решает): гладкий falloff = HFP-baked
  + identity (моя теория жива); harsh-бинарь = XHFP-raw + identity (revert
  матрицы); dead = unfed slot (feed-баг, `createShader:202`/VAO).
- Слоты: наши 5-9 vs Relictium 0-4 — коллизий нет; оба набора в XHFP-формате
  есть; биндинги обоих бэкендов на месте (MixinMultidraw 35-44 + base).
  Вопрос №2 search-01 ЗАКРЫТ статически (runtime-enable массивов — только
  in-client, но структурно всё связано).
- Дерево (скопировано юзером): V=FALSE (`MixinLevelRenderer`), синтез под
  флагом (IrisChunkProgram MM), items 2-5 (Iris/MixinGlStateManager/
  ShadowRenderingState), mixins.json +1. Identity цел (мой). require=1 НЕ
  применён (pending decision, CHANGES). Дубликаты патчей/entries безвредны.

## 2026-09-10 — Сборка V+reload: применено, собрано, развёрнуто (19:05)

### Состав (проверено diff до сборки)

- Скопировано юзером: V=FALSE, синтез под флагом, items 2–5, mixins.json +1.
- Моё сверх заметок: п.1 маркер `OVERLAY_TRACKING_SUPPORTED`; identity REVERT
  → оригинальная матрица (XHF P-raw корректна, identity давал бинарь);
  штамп `lmmat=orig`; FORKCLIP permanent (verdict); MVVALS-текст уже обновлён
  агентом; TRUECAP-комментарий → FALSE-вердикт; require=1 точечно (3 захвата
  матриц + 2 трекинга сэмплеров — все сегодня стреляют, безопасно).
- Item 6 (тень-атлас) НЕ тронут (probe-first позиция автора).
- Сборка зелёная (~3.5 мин; затык: stale GradleDaemon держал build/rfg —
  убит только демон, игра/лаунчер целы). Refmap fogColor цел. Деплой 19:05:30.
- Статус: `built+deployed, unverified`. Протокол: штамп (`solidred=false`,
  `lmmat=orig`) → MVVALS `|t|~1.6` → V-прогон (небо/свет/даль, F3!) →
  torch-trichotomy → 5×R → тени.

## 2026-09-11 — Вердикт 1281/1282 + ревизия света (dome vs sources)

### Ошибки (источник: log-probe 19:18–19:23)

- 1281: В СЕССИИ НЕТ (0 хитов). Исторически только post-toggle транзиенты
  (21:34/21:50 сессии с переключениями паков) => артефакт recreate-пути, не
  steady-state. Закрыт как причина.
- 1282: steady, мультиточка: ATLAS errBefore всегда; TERRAIN first-of-cluster
  (319/153) + water (324/155); deferred/composite pass-0; GLERR
  beginTranslucents всегда; FINAL всегда 0. Кадр стартует чистым (FINAL
  консумит) => генераторы: pre-ATLAS (shadow/sky/setup) + first-draw-per-prog
  + pass-0. Ранжир: (1) ONCE/first-setup аплоад мимо бинда; (2) depth-blit
  грань; (3) pass-0 стейт. ВЕРДИКТ: image-neutral (FINAL=0; BSL рендерит;
  исторически 1282 кочуют по пакам/сессиям, black стоит на Compl константой
  => НЕ причина чёрного). Гнать только если сломается картинка.
- NODISCARD footnote: на диске `105:751` discard ЕСТЬ — patched_shaders/
  дампит pre-experiment сорсы; GPU едет post-replace (прецедент RED). Диск ≠
  рантайм для experiment-строк.

### Свет (источник: чтение 105-terrain.fsh:748-795 + DoLighting 595-664)

- Albedo сэмплится (`textureAF(tex, texCoord)` ✓); normalM из
  `iris_NormalMatrix` ✓; shadowMult=1.0, тени внутри DoLighting (карта без
  террейна => terrain unshadowed = LIT, не black ✓ не причина).
- Dome (`ambientMult = f(lightmap.y)`) и sources (`blockLighting =
  f(lightmap.x)`) — ОБА через вершинный lmcoord => единая точка отказа
  подтверждена в третий раз. minLighting floor ~7% (скрины чернее — давка).
- Held-факел: ПРОВОДКА ЖИВА (`IdMapUniforms:37` PER_FRAME) + ЗНАЧЕНИЕ ЖИВО
  (`MixinItem` default 14) + СЛАБ по дизайну (~18% на 1м, ~5% на 3м —
  формуле `pow4(held*0.47/lViewPosL)`); `relativeEyePosition` sane (~0).
  Ручной свет — слабый буст, НЕ замена lmcoord.x. Его отсутствие на скринах
  диагнозу не противоречит (слишком слаб, чтобы спорить).
- Остаток: attribute-zeros vs matrix-missed (без изменений). Дальше только
  эксперимент `lmCoord=1` / passthrough (нужен go-ahead) или прямой
  feed-аудит слота 3 (нужен go-ahead).

## 2026-09-11 — Сессия 19:22: V=FALSE жив, torch мёртв, HFP опровергнут (лог)

### Факты (источник: log-probe сессии 19:18–19:23, штамп lmmat=orig, без R)

- V-фикс В ИГРЕ: `MVVALS mvT=(0.0,-1.62,0.05)` при cam в сотнях блоков
  (rotation-only, bob-масштаб; `-R*C` ушёл). require=1 не кирпичит (стартап
  чист, все 5 инъекций применяются). Ошибок кроме 1282/1281 нет, краша нет.
- Ночь: террейн чёрный, факелы-пламя видны, света не дают; день: вблизи
  чёрный + вдали fog. = lmcoord≈0 (ambient+torch мертвы) + прямое солнце +
  нормальный туман. Игрок (-109,63,421) — 435 от origin.
- HFP-buffers ОПРОВЕРГНУТ через BSL-нормали: BSL светится => слот NORMAL
  питается => VAO с Iris-атрибутами => XHFP live => матрица orig корректна.
  Остаток: attribute zeros (feed, слот 3) vs matrix never landed (ONCE-timing
  мимо бинда). Оба невидимы существующим пробам (UNIVALS не покрывает
  lightmap-матрицу; SOLIDSTATE — юниты, не атрибуты).
- Следующий шаг (нужен go-ahead на код): эксперимент `lmCoord=vec2(1.0)` в
  sodium-вершиннике (прецеденты RED/NODISCARD): ночь+факел → всё освещено =
  фрагмент/deferred/транспорт живы, вина attribute-or-matrix; затем
  `lmCoord=iris_LightCoord` (passthrough без матрицы): graded = атрибут жив
  (вина missed-upload), dead = unfed slot (feed-баг). Два билда, оба
  двусторонние. Без этого — только torch-retest (уже мёртв на 3 сборках).

## 2026-09-11 — Значения света 1.12.2 vs контракт + форк: цепочка сошлась

### Тракт значений end-to-end (источники: mc-source, Relictium, форк)

- Ванилла 1.12.2: `getCombinedLight = sky<<20 | block<<4`
  (`World:969-979`, `ChunkCache:82-92`); чанк-short'ы 0..240
  (`BufferBuilder.lightmap`, `BlockModelRenderer.getVertexBrightness`).
- Мешер Relictium: `FlatLightPipeline` <- `LightDataAccess.unpackLM` <-
  `compute:77` `state.getPackedLightmapCoords` (= vanilla combined, `Block:519`
  + slab-fallback). Никакого рескейла.
- Writer XHFP (`XHFPModelVertexBufferWriterNio:65-66`): сырые `light&0xFFFF`,
  `light>>16` (как форк `OculusTerrainVertexBufferWriterNio:93-94`, БЕЗ
  encode; HFP-writer с bake — не наш путь). VAO: LIGHT@16 USHORT2
  normalized=false => шейдер видит 0..240 float.
- Матрица orig (v+8)/256 на raw => pack `(x-0.03125)*1.06667` => [0..1] ✓.
  Форк: ТА ЖЕ матрица (`BuiltinReplacementUniforms:16-24`), ТОТ ЖЕ raw,
  доставка per-activation ПОСЛЕ glUseProgram (`Program:46-49`) — robust.
  Наша: ONCE в `setup()` — но бэкенд bind-first (`ChunkRenderShaderBackend:
  104-105/121-122`) => первый сетап уже с забинженной программой => ONCE
  приземляется. Доставка в порядке (статически).
- Гипотеза «разница 1.12.2 vs 1.16+ в значениях»: ОПРОВЕРГНУТА (конвенция
  0..240 та же; форк на 1.12.2 её исполняет и работает).
- Остаток: torch-dead на текущей сборке несовместим ни с чем выше => либо
  наблюдения stale (до-19:05/RED/roulette), либо VAO-state (массив слота-3
  не enabled на draw — проверить статически бэкенд-VAO-setup если тест
  провалится). ЕДИНСТВЕННЫЙ вердикт: night-torch на текущей сборке + F3.

## 2026-09-11 — Значения сошлись, виноват именно lmcoord (minLighting-доказательство)

### Факты

- Тракт значений (ванилла combined → мешер → XHFP raw → orig-матрица → пак
  [0..1]) — весь корректен; 1.12.2-vs-1.16+ разница ОПРОВЕРГНУТА; форк
  идентичен вплоть до чисел. Доставка: наша ONCE vs форк per-activation —
  bind-first доказан (`ChunkRenderShaderBackend:104-105`), ONCE приземляется.
- after-final READBACK 0.023–0.08 (ненулевой!): транспорт жив. Разбор
  `DoLighting 631-633`: `minLighting ≈ 0.07×rgb` НЕ зависит от lmcoord и
  доходит до экрана как раз ~0.03 на тёмном albedo. Вывод: до экрана доходит
  ТОЛЬКО floor; ambient (`ambientMult=f(y)`) и torch (`blockLighting=f(x)`)
  мертвы => **lmcoord≡0 точечно**, остальной свет жив.
- Неразличимо статикой: attribute-zeros (слот 3) vs matrix-missed. Оба дают
  lmcoord=0 при живом остальном. Дальше: (а) строгий night-torch (исключить
  crush/JPEG: факел на землю, 3м, взгляд в освещённое место + F3); (б)
  эксперимент `lmCoord=1` (нужен go-ahead); (в) VAO-state аудит слота-3
  (статический разбор setup массивов в бэкенде).

## 2026-09-11 — Вердикт 1281/1282 + ревизия света、「дневной чёрный」снят

### Ошибки (источник: log-probe 19:18–19:23)

- 1281: 0 хитов (исторически только post-toggle транзиенты => recreate-путь).
- 1282: steady (ATLAS-errBefore, first-draw-per-prog, pass-0, beginTranslucents),
  FINAL всегда 0. Ранжир: ONCE-аплоад мимо бинда / blit-грань / pass-0 стейт.
  Image-neutral (FINAL=0, BSL рендерит, кочует по пакам) => НЕ причина чёрного.
- NODISCARD footnote: диск `105:751` показывает discard, т.к. patched_shaders/
  дампит pre-experiment сорсы; GPU едет post-replace (прецедент RED).

### Свет по членам (источник: чтение 105-terr.fsh:748-795 + DoLighting)

- Albedo (`textureAF`) ✓; normalM (BSL-shared, жив) ✓; shadow→LIT (карта
  cleared 1.0, compare armed при HW=true ✓); sunColor вычисляется (≠0 днём) ✓.
- Мертвы ТОЛЬКО члены от lmcoord: `ambientMult=f(y)` (dome), `blockLighting=
  f(x)` (факелы/лава). minLighting floor ~7% доходит (after-final 0.03 ✓).
- Held-факел: проводка+значение живы, но СЛАБ по дизайну (~18%@1м) — не замена
  lmcoord.x, его отсутствие на скринах диагнозу не противоречит.
- «Дневной чёрный» (F3 22:21, sky 15): НЕТ ни одного prosun-кадра — все скрины
  ночь/рассвет/антисолнце/fog. При lmcoord=0 это ровно ожидаемое (солнца нет
  или сзади). Большей поломки (нормали/солнце) данные НЕ требуют.
- Остаток: attribute-zeros vs matrix-missed. Дальше: (1) MIDDAY prosun-тест
  (бесплатно, двусторонне: освещён = только lmcoord; чёрен = нормали/солнце
  тоже); (2) `lmCoord=1` / VAO-аудит (нужен go-ahead).

## 2026-09-11 — XHFP доказан live порядком инициализации; парадокс зафиксирован

### Факты (источники: log-probe 19:18–19:23 + чтение порядка инициализации)

- Лог: штамп `lmmat=orig` ✓; `MVVALS mvT=(0,-1.6,*)` при cam в сотнях блоков
  (V=FALSE жив) ✓; require=1 безопасен ✓; 1281 нет; краша нет; новой
  аномалии нет. READBACK after-terrain MAIN чёрный/composite почти чёрный =
  ночь + lmcoord 0 (согласуется).
- Порядок инициализации: `Iris.java:116-133` loadShaderpack+preparePipeline
  (deferred конструируется, флаг XHFP=true) — всё на старте, ДО первого
  `setWorld→initRenderer` (мир грузится позже). VAO/буферы XHFP с первого
  мира. Пересоздание VAO только на `reload()` (`SodiumWorldRenderer:271-276`,
  триггер вне R-пути — irrelevant для steady).
- ПАРАДОКС (всё проверено, всё сходится, факел мёртв): атрибут RAW live
  (формат+врайтер+биндинги+vanilla+BSL-нормали), матрица orig корректна и
  приземляется (bind-first), математика пака верна, программа наша
  (SOLIDSTATE bound=self). Остатки: (а) MIDDAY-prosun нет ни одного кадра —
  неизвестно, жив ли вообще солнечный тракт (если склон к солнцу освещён,
  виноват ТОЛЬКО lmcoord; если чёрен — нормали/солнце тоже); (б) ONCE-miss в
  экзотическом первом сетапе (недоказуемо статикой); (в) наблюдение
  (crush/дальность факела).
- Дальше: (1) MIDDAY: `/time set day`, склон к солнцу + F3 (бесплатно,
  двусторонне); (2) `lmCoord=1` (go-ahead); (3) VAO-проба слота-3 (go-ahead).

## 2026-09-12 — Сессия 12:37–12:40: NODISCARD-revert + PER_FRAME в игре

### Факты (источники: log-probe сессии + 14 скринов с F3)

- Сборка в игре: `[BUILDSTAMP] forkclip=true solidred=false nodiscard=false
  lmmat=orig` (1×, 12:37:36). Джары корректные. Сессия завершена чисто
  (Stopping/Restored default), без краша и MixinApplyError.
- NODISCARD-revert VERIFIED: листва с cutout-дырками, сквозь них небо (день,
  ForestHills). Статус: `verified 2026-09-12`.
- MVVALS 35×: mvT bob-scale (y −1.0…−1.7, z ±1.2), cam сотни → V=FALSE жив.
  Три сэмпла z≈−4 в шторм R (12:39:37–48) — транзиент, не V-chain.
- Гонка перезагрузок DEAD: 11× `Shaders Reloaded!` (12:39:08–12:40:03, все со
  следом PACKCFG/FORKCLIP/ATLAS BIND, без новых ошибок) — террейн одинаково
  чёрный до и после.
- Torch СТРОГО мёртв + купол мёртв: ночь, пламя без луж (Light 15/12); день +
  sky 15 = чёрный террейн; ночные склоны чуть подсвечены луной (прямой тракт
  частично жив). Диагноз: мёртв lightmap-координатный тракт (lmcoord≡0);
  BSL-маскировка handlight'ом и fullbright-сущности согласуются. Сущности
  освещены ⟹ lightmap-текстура ваниллы содержит данные.
- Аудит кода в срезе: патченный vsh 105 корректен
  (`(iris_LightmapTextureMatrix*iris_LightTexCoord).xy` + clamp, строки 155–156);
  `iris_LightCoord`→биндинг 3, VAO кормит LIGHT@16 в 3 (multidraw + oneshot);
  врайтер RAW (`light&0xFFFF`, `light>>16`); скейлы XHFP (model 32/65536,
  texture 1/32768) сходятся с UNIVALS; сэмплер террейна EXTERNAL на юнит 1.
  Остаток (всё runtime): нули в атрибуте / матрица не долетает / юнит 1
  клокается к sodium-проходу. Статус: открыто.
- 1282→1281: COMPPASS и `[GLERR] beginTranslucents` меняются на границе первого
  R (12:39:08/09). FINAL всегда 0 → нейтрально, не причина. Статус: noted.
- Открыто: белые вспышки + двойной орб + висячий квад травы (гипотеза —
  луна+bloom; проверка — тот же взгляд без шейдеров); SOLIDSTATE alphaTest
  false/0.5 (fb=319) vs true/0.1 (fb=58, после R); рост Direct Buffers
  +215→+779 MiB за сессию (watch-item); 0–9 fps в шторм R (цена компиляции).
- Дальше (без новых проб): ванилла-базлайн без шейдеров в ТОЙ ЖЕ точке;
  BSL-пара (handlight-дискриминатор); MIDDAY-prosun; взгляд-на-луну без
  шейдеров; висячий квад (есть/нет); затем `lmCoord=1` (нужен go-ahead).

## 2026-09-12 — shadow-террейн: пробел найден и закрыт

### DEAD F1-as-missing-bindings

`ai-exploration-handoff.md` §4 утверждал, что локации 5–9 никогда не включаются
и нужны два Redirect-миксина. Опровергнуто чтением:

- `MixinMultidrawChunkRenderBackend:24-47` — `@ModifyArg` уже добавляет биндинги 5–9
- `MixinChunkOneshotGraphicsState:46` — твин есть
- оба в `mixins.oculus.compat.sodium.json` при `defaultRequire: 1` (несовпадение
  дало бы `MixinApplyError`, запуски чистые)
- `XHFPModelVertexBufferWriterNio:120-139` — нормали/тангенты реально пишутся
- `SodiumTerrainTransformer:53,71` — `gl_Normal` → `iris_Normal`
- `IrisChunkProgram:185-188,217` — `iris_NormalMatrix` считается и грузится
- `IrisChunkProgramOverrides:199-209` — `bindAttribute` до `.build()`
- байткод Relictium `ChunkShaderBindingPoints`: 0,1,2,3,4 — коллизии с 5–9 нет

`verified 2026-09-12`. Реализовывать §4 не нужно.

### DEAD Shadow-Terrain-overlay-as-signal

`ShadowRenderer:104` объявляет `debugStringTerrain = "(unavailable)"` и до этой
даты нигде не присваивал. Строка F3-оверлея была захардкоженной заглушкой.
Любой вывод, опиравшийся на неё, недействителен.

### verified 2026-09-12 — террейн не попадал в shadow map

Три звена отсутствовали одновременно:

- `shouldRenderTerrain` (`:82,121`) читался из директив пака и использовался
  только в логе и debug-строке
- `createShadowFrustum` (`:281`) был определён, но **не вызывался** —
  `terrainFrustumHolder` оставался пустым
- в `renderShadows` (`:423`) рисовались только сущности и блок-сущности

Подтверждение по скриншотам сессии 12.09: на 9 и 11 (BSL/Sildurs, день) ближний
террейн чёрный, дальний освещён, переход резкий с прямыми краями. Это граница
shadowDistance: внутри неё пак выбирает из пустой карты и читает «в тени», за
ней уходит в ветку без теней. У Complementary `shadowDist=256.0` перекрывает
видимую дальность — отсюда равномерно чёрный кадр (скрины 5, 7) при том, что
BSL сохраняет освещённый дальний план. Одна причина, разный радиус.

Снимает противоречие «BSL работает, Complementary нет»: BSL не иммунен.

### verified 2026-09-12 — drawSelectionBox ронял альфу

`RenderGlobal.drawSelectionBox` (наведение крестика на блок) вызывает
`disableTexture2D` на юните 0 посреди рендера мира. `MixinGlStateManager`
гасил `albedoSampler` и дёргал `setInputs`, из-за чего все последующие
программы кадра пересопоставлялись в бестекстурный вариант. Отсюда потеря
альфы у частиц и пламени факела и прямоугольный шов у спрайта солнца
(скриншот 11). Под водой путь другой, поэтому симптом не проявлялся.

## Изменено

| Файл | Что | Статус |
| --- | --- | --- |
| `pipeline/ShadowRenderer.java` | добавлен shadow-террейн: `createShadowFrustum` + `setupTerrain` + `renderBlockLayer` SOLID/CUTOUT_MIPPED/CUTOUT, счётчик кадров, try/catch с деградацией | `compiled only` — не проверен |
| `mixin/state_tracking/MixinGlStateManager.java` | `disableTexture2D` больше не меняет состояние сэмплеров | `compiled only` |

Сигнатуры взяты из существующих таргетов миксинов этого дерева, не угаданы:
`setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V`
(`MixinLevelRenderer:156`) и
`renderBlockLayer(Lnet/minecraft/util/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I`
(`MixinRenderGlobal:15`).

TRANSLUCENT в shadow-проход намеренно не включён: карта depth-only, прозрачная
геометрия писала бы непрозрачные окклюдеры. Задокументированное ограничение,
совпадает с другими бэкпортами 1.12.2.

Новых проб не добавлено.

## Не закрыто

- Вода в BSL — translucent-программа не получает `u_ModelViewProjectionMatrix`,
  `u_BlockTex`, `u_LightTex` (предупреждения в логе). Отдельный срез.
- Яркие мобы после reload — `DEAD reload-race` снят: 11 одинаковых прогонов
  доказывают детерминированность, а не отсутствие дефекта. Искать, почему у
  entity-программ `availability.lightmap` false, при том что
  `destroyEverything()` ставит его в true.
- 70 инъекций с `require = 0` — несовпадение тихое. Критичным поставить
  `require = 1`, по одной.

## 2026-09-12 — Сессия 17:20–17:24: frustum-fallback в игре, 1282 персистит, вода-инвентарь

### Факты (источник: log-probe, 107060 строк; сборка 17:19:25 в игре)

- Чистый конец (`Stopping!`), 0 крашей, 0 `MixinApplyError`, 0 `@Shadow`-ошибок.
  Джары корректные (reobf, `relictium-1.2.0.jar`, без -dev/-all).
- 11 паков: Unbound → BSL (17:21:56) → Reimagined → Unbound×5 → Sildurs → Unbound.
- `[SHADOW]` entered 45, `ent=true terrain=true` всегда; halfPlane 256/128/110,
  be=false/true по паку. `shadow terrain pass failed` 0,
  `shadow frustum construction failed` 0, NPE 0 — шторм убит, проход идёт.
- `err=1281` — 0. `err=1282` — `[TERRAIN FB]` ×70 (drawFb 318/153 ↔ 323/155, затем
  56/48 ↔ 61/50 на BSL; `status=0x8cd5` константа; чередование 0/1282),
  `[COMPOSITE] err = 1282` 100+ вперемешку с 0; `[FINAL] err = 0` всегда.
  Статус: image-neutral персистит (FINAL=0), генератор не локализован (зонд читает
  ошибку после прохода). Вопрос Q1 в `docs/questions-for-architect.md`.
- Uniform-инвентарь (`GlProgram: No uniform exists with name:`, каждый reload,
  все паки): water — 9 имён ×17 (`u_ModelViewProjectionMatrix u_BlockTex
  u_LightTex u_ModelViewMatrix u_ProjectionMatrix u_ChunkOffset u_CameraPosition
  u_WorldTime u_FrameTimeCounter`); shadow — те же 8 `u_` +
  `iris_ModelViewMatrix iris_NormalMatrix gbufferModelViewInverse`; terrain —
  те же 8 `u_` + `iris_ModelViewMatrix`. Компиляция/линковка чистые (только
  `C7533`/`C7555`, `Vertex info`). Вопрос Q3 в `docs/questions-for-architect.md`.
- Визуал юзера на этой сборке: частицы чинены (подтверждает NPE-механизм),
  VL на ULTRA впервые работает (карта теней заполняется — проход пишет глубину),
  солнце под землёй (Q2), вода BSL невидима (Q3), срез чанков позади (Q4).

## 2026-09-12 — Архив 0912c: единственная дельта — require=1 (портирована, deployed 17:35:55)

### Сверка (источник: `git diff --no-index` архива против дерева)

- `MixinLevelRenderer` и `AdvancedShadowCullingFrustum` архива — байт в байт наши
  (diff 0). `ShadowRenderer` архива = уровень 0912b (краш-каст, без init, без
  return) — от дерева ОТСТАЁТ; архив как есть разворачивать НЕЛЬЗЯ.
- Дельта 0912c: комментарий + 3× `require = 0 → 1` в `MixinSodiumWorldRenderer`
  (swap-on-updateChunks-entry, NaN-rebuild Redirect, swap-back-on-drawChunkLayer).
  Механизм среза чанков: без свапа shadow-фрустум затирает список видимости
  главного прохода. Портировано 1-в-1.
- Реликт-источник сверен до деплоя: `updateChunks:188` читает `lastCameraX:218`
  (GET, ordinal 0 ✓), `drawChunkLayer:256` ✓. Подводный камень: `@Shadow`
  объявляет `lastCameraPitch/lastCameraYaw`, которых в `SodiumWorldRenderer:57`
  нет (только X/Y/Z) — сейчас не падает; за вопросом следит Q4.
- Статус: `built+deployed 17:35:55, unverified`. Вердикт — за запуском: стартует →
  свап применяется, срез искать в другом месте; `MixinApplyError` с именем
  инъекции → править дескриптор, не возвращать 0.
- Открыт `docs/questions-for-architect.md` (Q1–Q5 для другого агента: 1282-генератор,
солнце-под-землёй, вода-unifоrms, срез-вердикт, F3-скрин).

## 2026-09-12 — Ответы архитектора: проверено, 3 коррекции, 1 подтверждение

### Q4-step1 СНЯТ: `@Shadow` pitch/yaw существуют в деплойном жаре (javap-доказательство)

- Архитектор предположил, что несуществующие `@Shadow lastCameraPitch/lastCameraYaw`
  валят `MixinSodiumWorldRenderer` целиком. Проверка `javap -p` ДЕПЛОЙНОГО
  `relictium-1.2.0.jar`: все 5 полей на месте (`lastCameraX/Y/Z/Pitch/Yaw`),
  `updateChunks(Frustum,float,boolean,int,boolean)` и
  `drawChunkLayer(BlockRenderLayer,double,double,double)` сигнатуры совпадают.
- Реликт-ИСХОДНИК (`SodiumWorldRenderer:57`) показывает только X/Y/Z — исходник
  СТАРЕЕ деплойного жара. Урок: для миксин-таргетов верить `javap` жара, не исходнику.
- Следствие: `@Shadow` резолвится, миксин применяется (доказано и NPE-инъекцией),
  require=1 — валидный эксперимент, вердикт за запуском. Правок не нужно.

### Коррекция архитектора №1: FORKCLIP ПРИМЕНИЛСЯ (его вывод инвертирован)

- Точные сеты варнингов (log-probe verbatim): terrain — 9 имён БЕЗ
  `u_ModelViewProjectionMatrix` (значит юниформ ЕСТЬ в программе = используется =
  FORKCLIP-строка совпала); water — 9 имён С `u_ModelViewProjectionMatrix`
  (water-вершинник его не юзает, компилятор выкинул); shadow — 11 без u_MVP.
- `[FORKCLIP] solid vertex clip replaced` ×17, `NOT FOUND` — 0.
- Следствие: FORKCLIP жив на terrain и это ТО, что рисует террейн. НЕ снимать.
  `verified 2026-09-12`.

### depthtex2-порядок: механизм схлопывания неприменим к воде обоих паков

- BSL `gbuffers_water.glsl`: `depthtex2` объявлен (:57), НЕ используется ни разу;
  вода читает только `depthtex1` (:624, water-fog thickness). Complementary:
  `depthtex2` только декларация (`lib/uniforms.glsl:80`), использований 0.
- Порядок `beginHand(); beginTranslucents();` (`MixinRenderGlobal:30-41`,
  комментарий про 1.2.7) подтверждён как цитировал архитектор, но глубина
  `depthtex1` (opaque-only до translucent) при нём КОРРЕКТНА; коллапс depthtex1≡
  depthtex2 на воду не действует (второй никто не читает). Перестановка
  отложена (upstream-дивергенция реальна, но не причина воды). Вода → за Q1
  (composite-flip портит colortex1/vl/refraction) — приоритет архитектора поддержан.

### Q2-статика: конструкция shadowModelView == форк, расхождения нет

- `MatrixUniforms:22-26`: `shadowModelView` = `createShadowModelView(...)` →
  `ShadowMatrices.createModelViewMatrix` (тот же порядок/константы, что форк;
  сверено через iris-ref). Конвенция world→shadow у обеих одинакова; гипотеза
  «наша включает абсолютную трансляцию, а должна player-space» противоречит
  рабочему форку с тем же кодом. Остаток-непроверено: ВХОДЫ celestial
  (`getCelestialAngle` 1.12.2 vs 1.16 — заявлено одинаковым, не сверено) и аплоад
  `sunPosition` форк-vs-наш. Матрицы не трогать.
- Q1-процедура принята: пересечение drawBuffers∩сэмплеры по чётности флипа;
  construction-time снапшоты (`CompositeRenderer:78,97,130`) статичны — генератор
  «через кадр» согласуется и с consume-next-error от terrain-стороны
  (318/153 vs 323/155), чистая composite-петля не доказана. Следующий шаг —
  перечислить DRAWBUFFERS + colortex-refs по composite-проходам Complementary.

## 2026-09-12 — Сессия 18:13–18:38: require=1 вердикт — игра стартует, свап применяется

### Факты (источник: log-probe, 171700 строк; сборка 17:35:55 в игре)

- Чистый конец (`Stopping!`), 0 крашей, 0 `MixinApplyError`, 0 `@Shadow`-ошибок.
  Вердикт эксперимента: **свап видимости применяется** (все 3 инъекции встали).
  Срез чанков при живом свапе — искать в другом месте (кандидаты архитектора:
  NaN только для X; семантика swap-on-transition; коллизия shadowFrameCounter
  с ванильным счётчиком). Визуальный вердикт юзера (срез остался?) — запрошен.
- 14 паков: Unbound×7 → BSL×2 → Unbound×3 → **sildurs-vibrant-shaders-v1.22-medium**
  (18:37, впервые) → Unbound. `[SHADOW]` entered >100, `terrain=true` всегда,
  failures 0. halfPlane: 256 → **64.0/1024** (18:15:39, смена настройки/профиля) →
  BSL 256/be=true → Unbound 256/be=false.
- 1282-уточнение (новое): shadow-viewport проходы `err=0` ВСЕГДА; gbuffer —
  **первый SOLID каждого цикла `err=1282`, повторы `err=0`**. Генератор живёт
  в first-draw-per-cycle (ONCE-аплоад мимо бинда? first-setup стейт?), не в
  steady. `[COMPOSITE]` 1282 персистит, `[FINAL]` всегда 0, `err=1281` — 0.
- Новые benign-варнинги: парс block ID map (`furnace/redstone_torch has no
  property lit` — пак новее 1.12.2), sildurs menu elements (`Nether_Fog`,
  `Godrays_Quality`, `sunPathRotation` unresolvable). Не миксины, не GL.

## 2026-09-12 — Nether-доказательство: мёртв именно block-light (lmcoord.x)

### Факт (источник: скрины юзера, Sildurs, ад, сборка 19:12)

- В аду sky-light = 0 по построению: ЕДИНСТВЕННЫЙ источник света террейна —
  block-light (лава рядом). Террейн ЧЁРНЫЙ при светящейся лаве (emissive жив =
  фрагмент жив), красный wash даёт только туман (цвет тумана пака, не свет).
- Вывод: мёртв lightmap-координатный тракт ЦЕЛИКОМ (x и y), без конфаундов
  солнца/теней/нормалей (в аду их нет). `verified 2026-09-12` как discriminating
  test. Следствие: эксперимент `lmCoord=1` в sodium-вершиннике (запрошен с
  09-11, нужен go-ahead) — точный билатерал: ад осветлится = фрагмент/deferred
  живы, вина attribute-or-matrix; останется чёрным = свет умирает позже вершины.

## 2026-09-12 — Краш Video Settings 19:13: options-mixin несовместим (FIX DEPLOYED)

### Факт (источник: crash-2026-09-12_19.13.39-client.txt)

- `GuiOptions → SodiumOptionsGUI.<init>:51 → NoClassDefFoundError:
  SodiumGameOptionPages`, причина `MixinPreProcessorException: Attach error for
  mixins.oculus.compat.sodium.json:options.MixinSodiumGameOptionPages →
  IrisSodiumOptions::createMaxShadowDistanceSlider` → `ClassNotFoundException:
  IrisSodiumOptions` (класс ЦЕЛ в жаре: 9255 байт, javap чист — падает attach,
  не загрузка). Первое появление за всё время (58 репортов проверены) — раньше
  Video Settings просто не открывали.
- НЕ связано с `MixinGlStateManager` (последний коммит файла — базовый
  `6ad8d57c6`; правка в workdir — копия другого агента, не моя; краш вообще
  в другом файле).
- ФИКС: `MixinSodiumGameOptionPages` убран из `mixins.oculus.compat.sodium.json`
  (1 строка; цена — нет Iris-слайдеров в Sodium-GUI, шейдерпак-экран цел).
  Re-enable — только после синхронизации с Relictium-GUI. Статус:
  `built+deployed 19:32:57, unverified` (нужно: Video Settings открывается).

## 2026-09-12 — Смерть шейдеров 19:41: деплой поверх запущенной игры (НЕ баг кода)

### Факт (источник: log-probe сессии 19:14–19:43 + mtime жара)

- `Failed to create shader rendering pipeline, disabling shaders!` 17×: NPE
  `Objects.requireNonNull → CenterDepthSampler.<init>:52 →
  DeferredWorldRenderingPipeline.<init>:219` — строка 52 это
  `requireNonNull(getResourceAsStream("/centerDepth.fsh"))`: ресурс не найден.
- Первое падение — 19:41:25 (выход из ада = первое пересоздание пайплайна
  в сессии); до этого пайплайн жил с 19:17. В 19:32:57 деплой перезаписал
  `mods/oculus-mc1.12.2-0.1.jar` поверх ЗАПУЩЕННОЙ игры: загруженные классы
  продолжили работать из памяти, а ленивый `getResourceAsStream` полез в
  перезаписанный zip и вернул null. Совпадение с выходом из ада случайно.
- Следствия: свитчи паков и R после 19:41 — все NPE → vanilla; `[SHADOW]`/
  `[FORKCLIP]` молчат после 19:29:38 (не признак, а простой — проходы жили
  до 19:32+). Лечится рестартом, кода не требует.
- Правило процесса: деплой только при закрытой игре (`docs/current-state.md`).
  `verified 2026-09-12`.

## 2026-09-12 — lmCoord=1 билатерал задеплоен (20:11:59) + уроки сборки

### Что сделано (код, временное, с откатом)

- `SodiumTerrainTransformer.FORCE_LMCOORD_ONE = true` (public): sodium-вершинник
  подменяет `gl_MultiTexCoord1/2` на `vec4(1,1,0,1)` вместо `iris_LightTexCoord`.
  Kill: ад/ночь полностью освещены = фрагмент/deferred/транспорт живы, вина
  attribute-or-matrix (дальше passthrough); всё равно чёрный = свет умирает
  позже вершины. Откат — флаг в false.
- `[BUILDSTAMP]` расширен: `lmforce={true}` — идентификация билда в логе.
- Статус: `built+deployed 20:11:59, unverified`. Протокол: рестарт (не R!) →
  штамп `lmforce=true` → ад/ночь → скрин.

### Признание побочки H1: VL умерла от пустой карты (предсказуемо, мой недосмотр)

- С выключенным shadow-террейном в карте только сущности → волюметрике
  не от чего маршировать → VL на ULTRA погасла. Это следствие флага, не новый
  баг; вернётся вместе с террейном после H1-вердикта. Диск солнца — отдельный
  тред (позиция, не карта).
- Урок: диагностические флаги с глобальным эффектом проговаривать заранее.

### Урок сборки: `clean` висит, инкремент работает

- Два `clean compileJava reobfJar` зависли (7 и 10 мин, убиты; `build/libs`
  оставался вытертым). Инкремент без clean: `compileJava` 38с (правки
  реально перекомпилированы, 1 executed) + `reobfJar` 23с — зелёные, джар свежий
  (3029130, 20:11:59). Проверка свежести — mtime жара + `[BUILDSTAMP]` в логе,
  не вера в UP-TO-DATE. `clean` — только при подозрении на stale.

## 2026-09-12 — Поправка калибровки: 1.0-эксперимент был void, 240 задеплоен

### Факт (источник: чтение патченного 105 vsh)

- Дамп 20:17:08: `lmCoord = (iris_LightmapTextureMatrix * vec4(1.0f,1.0f,0,1)).xy`.
  Матрица (v+8)/256 маппит 1.0 → 0.035 → пак → lmcoord≈0.004 ≈ сам баг.
  Вердикт «не засветилось» по скринам 20:17–20:18 — VOID (это сборка 20:11,
  не 20:30). Скрины ПРЕДШЕСТВУЮТ 240-билду.
- Исправление: `vec4(240,240,0,1)` → (240+8)/256=0.969 → пак → 1.0 (та же
  константа, что fullbright сущностей). Задеплоено 20:30:17, закоммичено
  `29ba89445` (всё дерево). Вердикт ждёт прогона.
- Побочно доказано: дамп = post-transform GL-сорс (iris_-имена, u_MVP-декларации
  на месте) — дампу можно верить про AST-трансформер.
- Теория glColor.a=0: DEAD — пак страхуется (`if (glColorRaw.a < 0.1) = 1.0`,
  дамп 105:439-441). vanillaAO≈1 при любом атрибуте.

## 2026-09-12 — Ридбэк-вердикт 23:31: геометрия жива, свет мёртв, парадокс формализован

### Факты (источник: log-probe [READBACK]/[DEPTHCOV]/[SOLIDSTATE] сессии 23:28–23:32)

- after-terrain MAIN/ALT: `0,0,0` + depth пишется (DEPTHCOV frac до 1.0!) →
  фрагменты растеризуются (discard НЕ срабатывает → albedo+alpha живы), цвет 0.
- after-deferred MAIN всегда 0; after-composite ~0–0.05; after-final вариабелен
  (камера). `[TERRAIN FB]` complete, `err` 1st=1282/rest=0.
  `[SOLIDSTATE]` bound=self везде (16/16, 13/13, 120/120, 25/25) — биндинг чист.
- Сборка 240 активна, дамп 23:32:28 подтверждает `vec4(240...)` в GL.
  Вердикт: вина downstream вершины. Attribute/matrix для чёрного оправданы.

### Парадокс (математика vs экран)

- При lightmap=(1,1): block = 48×(0.18,0.11,0.08)×437×XLIGHT_I ≥ ~5 при sane
  константах; scene = light×shadow + ambient(~0.5)×1. Экран ~0. Несовместимо
  ни с одним членом — значит ложна одна из «доказанных» посылок. Кандидаты:
  (a) BSL-иммунитет устарел — BSL не проверялся с 13:49 (до shadow-террейна!);
  если BSL сейчас тоже чёрен — это РЕГРЕССИЯ наших сборок, не пак-специфика;
  (b) «лава светится» = fog-wash, а не emission (тогда NaN-гипотеза жива);
  (c) текстуры/альфа «видны» — данные старых сборок.
- Дешёвый решающий тест (без сборки): BSL днём на текущей сборке. Светлый =
  пак-специфика (продолжаю uniform-охоту); чёрный = регрессия (бисектим
  15:33→17:35→19:12→19:32→20:30).

## 2026-09-12 — DoLighting-аудит завершён: всё сошлось к 240-прогону

### Карта входов Complementary-terrain (источник: чтение mainLighting 1-575 + дампы)

- `ambientMult=1.0` локально; `directionShade=1.0` дефолт; `skyColor` ЖИВ
  (SKYPROBE 0.47/0.64/1.0 днём); `blocklightCol` константа; `glColor.a` под
  страховкой; `normalMatrix` грузится безусловно (`IrisChunkProgram:217`);
  CUSTOM_PBR выключен (в 105 fsh нет) — NaN-ветка через cpbr закрыта.
- При lmforce=240 математика даёт ЯРКО (block ~48×const, ambient ~0.5):
  чёрный экран с этим несовместим ни по одному члену. Остаток: либо значение
  не доехало до GL (проверено: дамп=post-transform, доехало), либо 240-прогон
  ещё не выполнен (скрины 20:17 — сборка 20:11!). Статика упёрлась в рантайм:
  240-прогон решает (светло = вина attribute-or-matrix; чёрный = downstream).
- Relictium interim: packing light (raw ≡ форку числами), бинд unit-1 стабилен
  (tex1=14), parity-hunk без TRANSLUCENT-исключений, PBR-disable benign
  (прежний аудит). Обвинение Relictium не подтверждается; остаток-diligence:
  PBR-семплеры паков при выключенном PBR и unit-1-контент — после света.

## 2026-09-12 — BSL-вердикт 23:59: транспорт жив, вина — Complementary-фрагмент

### Факты (источник: скрины юзера, BSL Nether + ночь, сборка 240)

- BSL ночь и ад ОСВЕЩЕНЫ при форсированной единице: varying=1 доходит до GL,
  фрагментная математика BSL, композит и транспорт — все живы. «Поломка BSL»
  — это сам эксперимент (общий трансформер, fullbright везде); откатится флагом.
- Complementary чёрен с ТЕМ ЖЕ forced-varying, тем же VAO, той же матрицей.
  Разница — только фрагмент и его uniform-входы. Структура со стороны порта
  проверена целиком: bindAttribute до link (Overrides:199-211), uniforms =
  initUniforms (common+builtin, non-null), VAO-биндинги 0-9, оба врайтера пишут
  light@16, stride 44 везде, backend.vertexFormat = XHFP (иначе краш на
  getAttribute). Остались только ЗНАЧЕНИЯ: mesher-light, uniform-values в GL,
  GetShadow-выход.
- Кандидат №1 теперь: GetShadow-цепь (карта entities-only при H1 + shadowcolor
  не рендерится вообще). Дешёвые тесты без сборки: (а) SHADOW_QUALITY=-1:
  засветилось = GetShadow убийца; (б) overworld-лава с шейдерами (NaN-тест).

## 2026-09-13 — UNIVAL: read-only дамп значений uniform (задеплоен 01:23:34)

### Мотивация (исчерпание статики)

- Вся цепочка порта структурно чиста (VAO/врайтеры/биндинги/аплоадеры/GL-вызовы
  проверены чтением), все значения sane-on-paper, экран чёрен. Остаток — только
  runtime-значения в terrain-программе. LWJGL2 не умеет матричные геттеры, но
  скаляр/векторные `glGetUniform{,i}` ЕСТЬ — ими и читаем. Код только читает
  (программа забиндена, bound==self доказан), active unit не трогаем, всё в
  try/catch, one-shot на программу. TEMPORARY, в списке уборки.
- Читаем: skyColor/fogColor/cameraPosition (vec3), timeAngle/sunAngle/
  nightVision/blindness/rainStrength (float), worldTime (int).
- Kill-mapping (каждый исход убивает ветку): skyColor=(0,0,0) → miss аплоада;
  timeAngle заморожен/не тот → celestial-фикс; cameraPosition=(0,0,0) → фикс
  камерного uniform; worldTime=0 → WorldTimeUniforms; всё sane → математика
  фрагмента оправдана, смотреть deferred/composite (Q1).
- Статус: `built+deployed 01:23:34, unverified`. Протокол: рестарт → мир 30с →
  лог, строки `[UNIVAL]`.

## 2026-09-13 — Настройки исчерпаны: охота сужена до двух подозреваемых

### Факты (источник: юзер перебрал опции пака — без эффекта)

- Раз опции (включая SHADOW_QUALITY) картину не меняют — убийца либо безусловен,
  либо вне гейтов опций. BSL-ночь-с-форсом доказала: varying=1 доходит,
  матрица (v+8)/256 села, транспорт/композит живы.
- Остаток строго: (1) GetShadow-цепь Complementary-фрагмента (карта entities-only
  при H1 + shadowcolor не рендерится — непроинициализированная VRAM; NdotLM≤0
  при солнце-под-землёй даёт shadowMult=0 и душит direct); (2) uniform-значения
  terrain-программы (аплоад по коду есть, значения в GL не подтверждены).
- Нужно от юзера (бесплатно): (а) результат SHADOW_QUALITY=-1 днём (если уже
  пробовал — сказать); (б) overworld-лава с шейдерами; (в) переключиться на
  Complementary (перегенерит дамп 105: XLIGHT_I-resolved + GetShadow-путь).
- Следующий кодовый шаг — по исходам: (1) → чиню карту/координаты + возвращаю
  террейн после H1; (2) → чиню аплоад uniform.

## 2026-09-13 — NIGHT-перечитка + DRAWPROG-зонд + бриф архитектору (DEPLOYED 15:40:19)

### Разбор по заказу юзера (источники: fork Transformer/Overrides/XHFP/Uniforms, modern SodiumTransformer/SodiumShader, vanilla EntityRenderer:852, наши Pipeline:141-148/CommonUniforms:50-130)

- DoLighting ПАКА одинаков везде (математика не портирована — она пака). Разница
  только во ВХОДАХ. Наш uniform SET для sodium-террейна полон vs форк:
  screenBrightness/eyeBrightness/eyeBrightnessSmooth/rainStrength/wetness/
  skyColor/fogColor/far/eyeAltitude/HardcodedCustom(rainFactor/eyeBrightnessM) —
  всё wired. Не в сете дело.
- API-шов 1.12.2: ванилла даёт (v+8)/256 через fixed-function TEXTURE-стек
  (EntityRenderer.enableLightmap: scale 1/256 + translate 8 при КАЖДОМ дрове
  террейна). Порт заменяет uniform'ом iris_LightmapTextureMatrix (наш upload
  PER_FRAME; форк/модерн ONCE). Ловушка шва: промах аплоада = НУЛЕВАЯ матрица
  (не identity!) — форк документирует тот же хазард (ProgramUniforms:60-76:
  once-then-null, location-miss дропает без варна). Raw-атрибуты 0..240 шаг 16
  (World:979/ChunkCache:92, SHORT UV1) + матрица — обе стороны согласны.
- Остаток-подозреваемый за слабый аккумулятор (0.48 вместо яркого): матрица ZERO
  в момент draw => lmCoord=(0,0) вопреки 240-форсу => block=0, ambient=0.
### Эксперимент LMCOORD-VIEW (билатерал, задеплоен 14:59:50)

- `color.rgb *= finalDiffuse;` -> `gl_FragData[0] = vec4(lmCoord, 0.0, 1.0);
  return;` (живой varying из рисующей программы).
- Kill: ЖЁЛТЫЙ (1,1) → матрица+форс живы, слабость на scene/shadow-стороне;
  ЧЁРНЫЙ/КРАСНЫЙ (0,0)/(1,0) → lmCoord=0 → чинить upload матрицы (вероятно,
  вернёт fullbright и перевернёт всю картину).
- Дисциплина: игра закрыта при деплое; трактовка скрина только после BUILDSTAMP.

### Вердикт (источник: скрины 14:42, DISCARD-билд)

- Террейн ИСЧЕЗ полностью: небо+облака, парящие факелы/мобы/луч, хотбар.
  Парящий текстурный блок справа внизу = held-блок (hand-проход, unaffected ✓).
  Программа 16 — единственный рисовальщик террейна. «Второй рисовальщик» DEAD.
- Следствие: «текстурные» скрины под константными патчами (magenta/darkness) —
  stale-билды без перезапуска. УРОК-ПРОЦЕСС: трактовать скрин только после
  проверки BUILDSTAMP текущей сессии в логе.
### Чистый билд (задеплоен 14:46:47): все DEBUG_*=false

- Активны только: FORKCLIP (permanent), FORCE_LMCOORD_ONE, FORCE_GLCOLOR_ONE,
  camerapos-live. Фрагмент — авторский код пака без вставок.
- Kill: ТЕКСТУРНЫЙ террейн → баг уже пофикшен фиксами uniform/атрибутов, дальше
  portrayal: снимать форсы по одному, возвращать H1, проверять солнце/тени/воду;
  ЧЁРНЫЙ → баг жив, форсы его не маскировали, бисекция заново со строгими
  рестартами.
- Протокол СТРОГИЙ: игра ЗАКРЫТА при деплое (готово) → запуск → мир → скрин;
  я сверю BUILDSTAMP сессии ПЕРЕД трактовкой.

### Вердикт (источник: скрины Unbound+Reimagined 14:30-14:31, F3: Reimagined_r5.5.1)

- Мадженты НИГДЕ: террейн текстурный на обоих паках, луч розовый-норма, факелы/
  лава норма. Программа 16 (bound, link clean, patch applied) видимый террейн
  НЕ рисует. Существование второго рисовальщика подтверждено визуально.
- F3-приданое: Light 15 (15 sky, 11 block), Shadow Terrain (unavailable),
  Shadow Entities 119-121/121 (тени сущностей живы — H1 держится).
### Эксперимент DISCARD-ALL (билатерал, задеплоен 14:38:04)

- `void main() { discard;` в GBUFFER_SOLID-фрагменте: убивает все фрагменты
  программы 16 включая записи глубины.
- Kill: террейн ИСЧЕЗ (небо в дырах + DEPTHCOV frac->0) → рисовальщик один
  (программа 16), «текстурные» наблюдения пересмотреть; ТЕКСТУРА ОСТАЛАСЬ (с
  окклюзией) → второй рисовальщик независим (пишет и цвет и глубину) → искать
  его (ванильный чанк-путь? залипшая программа? — следующим шагом draw-time
  проба программы в момент multidraw).

### Парадокс (источник: log-probe сессии 14:15 + скрины 14:16-14:18)

- [TERRAIN PROG] 30/30: SOLID/CUTOUT/CUTOUT_MIPPED → handle 16
  (sodium:chunk_shader_for_gbuffers_terrain), TRANSLUCENT → 19. Override never
  null, хендлы стабильны. Ошибок линка/компиляции НЕТ.
- Программа 16 с patch'ем выводит пространственную КОНСТАНТУ, но экран показывает
  ТЕКСТУРНЫЙ террейн, а ридбек не-константу (0.0/0.484/0.55/факел/0.453).
  Константная программа не может рисовать текстуру. DARKNESS-VIEW тем самым
  ответа не дал (не белый/чёрный, а текстура) — вопрос «darkness 0/1» ОТЛОЖЕН,
  сначала установить рисовальщика.
### Эксперимент MAGENTA-MARKER (билатерал, задеплоен 14:27:02)

- Тот же replace, выход `vec4(1.0, 0.0, 1.0, 1.0)` — мадженты в сцене нет.
- Kill: MAGENTA-террейн → рисует программа 16 (пересмотреть константу);
  ТЕКСТУРА осталась → программу 16 не видно (второй рисовальщик: vanilla-путь?
  stale? перезапись colortex0 после террейна? — искать его).

### Ответ на вопрос юзера (источники: mainLighting.glsl:574, fork ProgramBuilder:1084-1087, наш ProgramUniforms:380-384)

- Complementary НЕ гардит: `color.rgb *= pow2(1.0 - darknessLightFactor);`
  (lib/lighting/mainLighting.glsl:574) — один голый вызов, без #ifdef. Пак
  полагается на лоадер.
- OptiFine 1.12.2: uniform'а не знает (концепт 1.19+, Вардена нет) → никогда не
  аплоадит → GL default 0.0 → `pow2(1-0)=1` → no-op. «Игнорирование» = дефолт GL.
- Форк (net.oculus): то же ЯВНО — `case darknessFactor/darknessLightFactor:
  uniforms.addFloat(name, () -> 0.0F)` (ProgramBuilder:1084-1087) + expression-
  путь `return 0.0` (CustomUniformExpressionManager:1390-1392).
- Наш порт: `externallyManagedUniform` лишь кладёт имя в `externalUniformNames`
  (ProgramUniforms:380-384) — НИКТО не аплоадит (grep подтверждает: только
  объявление). По статике должен быть GL-default 0 = безвреден. Если в кадре 1 —
  пишет кто-то вне холдера (алиасинг локаций? stale? — искать после вердикта).
### Эксперимент DARKNESS-VIEW (билатерал, задеплоен 14:05:58)

- `color.rgb *= finalDiffuse;` -> `gl_FragData[0] =
  vec4(vec3(pow2(1.0 - darknessLightFactor)), 1.0); return;` — значение из
  РИСУЮЩЕЙ программы, без location-запросов (урок NOLOC-сессии 13:49).
- Kill: БЕЛЫЙ террейн → darkness=0, невиновен → охота на NaN (GGX/highlight);
  ЧЁРНЫЙ → darkness=1 → ищу писателя, затем штатный фикс `() -> 0.0F` как у форка.

### Вердикт (источник: [READBACK] сессии 13:38, Unbound/Reimagined)

- finalDiffuse (пост-sqrt, до хвоста) = 0.46-0.61 серый: Unbound 0.465/0.484,
  Reimagined 0.48/0.61/0.50. НЕ ноль, НЕ пересвет. Аккумулятор СЛАБ (~0.5 вместо
  расчётных ~2): lmCoord-форс даёт меньше, чем арифметика на бумаге (копать позже —
  сейчас не это убивает).
- Арифметика убийства: real = texel(~0.5, TEXELVIEW) × 0.48 + highlight, затем
  `*= pow2(1-darknessLightFactor)`. Readback реального выхода = 0.0 EXACT.
  Кандидаты: (A) darknessLightFactor=1 (×0); (B) lightHighlight=NaN (GGX 0/0 →
  NaN в UNORM → 0). Других операций между нет (строки 648-652 прочитаны целиком).
- NOTA: `darknessLightFactor` нигде не аплоадится (только extern-объявление) —
  по коду должен быть 0 (безвреден). Если UNIVAL покажет 1 — ищем писателя;
  если 0 — охота на NaN (GGX/normal).
### Шаг (задеплоен 13:46:47, без смены поведения)

- UNIVAL f1-список расширен: +darknessLightFactor, +darknessFactor (one-shot read
  живого значения в terrain-программе). Протокол: рестарт → мир 30с → лог-probe
  `[UNIVAL]` (FINALVIEW/forces всё ещё активны, картину не меняют для замера).

### Вердикт (источник: скриншоты юзера 13:28, Complementary + TEXELVIEW-билд)

- Террейн ТЕКСТУРНЫЙ, плоский (без затенения): земля, полосы dirt, факелы,
  стекло/луч маяка. Тексель (textureAF × glColor) жив, варьирующие живы.
- Sildurs чёрный — ОЖИДАЕМО: якоря `DoLighting(color,` в нём нет, форc
  не применился (в логе `[TEXELVIEW] ... NOT FOUND`), его чернота — исходный
  баг без изменений. Тот же метод добьёт его после Complementary.
### Эксперимент FINALVIEW (билатерал, задеплоен 13:34:09)

- `color.rgb *= finalDiffuse;` -> `gl_FragData[0] = vec4(finalDiffuse, 1.0);
  return;` (только GBUFFER_SOLID, self-verifying).
- Kill: ЯРКИЙ аккумулятор → вина в хвосте (единственный убийца там —
  `*= pow2(1.0 - darknessLightFactor)` при darknessLightFactor=1 → чинить uniform,
  не форсить); ЧЁРНЫЙ → вина выше (blockLighting/sceneLighting/minLighting/
  directionShade — следующий шаг просмотр blockLighting).

### Вердикт (источник: скриншоты юзера 13:20, Complementary)

- Террейн ЗЕЛЁНЫЙ (кадры 3,4; луч маяка и небо живые). Значит FragData[0]->MAIN
  маршрутизация РАБОТАЕТ, шейдер выполняется до финального store, discard не
  срабатывает (иначе был бы фон, не зелень). Ветка FBO/DRAWBUFFERS/Q1 для террейна
  DEAD. `color` вычисляется в 0 внутри main() между textureAF (715) и store (777).
- Бонус-наблюдение: отдельные блоки (правый нижний угол) показывают ТЕКСТУРЫ —
  идут другим проходом/программой (не GBUFFER_SOLID) либо это entities. Не
  преследовать до вердикта TEXELVIEW.
### Эксперимент TEXELVIEW (билатерал, задеплоен 13:24:08)

- Вставка `gl_FragData[0] = vec4(color.rgb, 1.0); return;` ПЕРЕД вызовом
  DoLighting: показывает до-световой тексель (textureAF × glColor).
- Kill: ТЕКСТУРЫ видны → тексель жив, вина внутри DoLighting (следующий шаг —
  просмотр finalDiffuse: заменить `color.rgb *= finalDiffuse;` на вывод);
  ЧЁРНЫЙ → тексель сам нулевой (textureAF/LOD выборка на пути ЭТОГО пака —
  BSL пользуется той же формулой трансформера, так что это будет
  pack-specific, не доставка).

### Факты (источник: [READBACK] сессии 12:47 + UNIVALS + BSL-source)

- Один движок, одни форсы: BSL after-terrain MAIN=(0.54,0.48,0.43)/(0.60,0.37,0.22)
  (земля!), Sildurs частичный, Complementary=0. Зонд валиден (BSL-контроль).
- Вершинные выходы для обоих паков одинаковы (тот же трансформер): lmCoord=1,
  glColor=1 (force), texCoord=iris_TexCoord*3.05e-5 (UNIVALS: modelScale=4.88e-4,
  textureScale=3.05e-5 — кодировка сырых атрибутов, BSL доказывает корректность),
  geometry на месте (DEPTHCOV frac до 0.9). Связка fragment.glColor=glColorRaw
  (program/gbuffers_terrain.glsl:54,22) корректна — теория unlinked-varying DEAD.
- spriteBounds-дегенерация при mc_midTexCoord=0 — безвредна (bounds симметричны
  ±texCoord, clamp оставляет sampleUV нетронутым). DEAD.
- mvLoc=-1 в первом UNIVALS — артефакт разных программ после переключений паков
  (локации меняются: 11, -1, 2), не диагноз. Не преследовать.
- glColor=0 как причина DEAD для Complementary: BSL доказывает доставку (те же
  атрибуты/форсы), Complementary при белом glColor всё равно 0.
### Эксперимент GREENSTORE (билатерал, механизм RED — доказанно достигает экрана)

- `DEBUG_GREEN_STORE=true`: `gl_FragData[0] = color;` -> `vec4(0,1,0,1); return;`
  (только GBUFFER_SOLID; BSL store `= albedo;` — мимо, логируется NOT FOUND).
- Kill: ЗЕЛЁНЫЙ террейн → FragData[0]->MAIN маршрутизация жива, `color` сам
  вычисляется в 0 (следующий шаг — бисекция математики DoLighting); ЧЁРНЫЙ →
  FragData[0] не доходит до MAIN (вина FBO/DRAWBUFFERS, значение color
  иррелевантно, вопрос Q1).

## 2026-09-13 — glColor=0 подозреваемый (FORCE_GLCOLOR DEPLOYED 12:45:34, затем DEAD см. GREENSTORE выше)

- `105.fsh:719 color.rgb *= glColor.rgb` идёт ДО DoLighting. `glColor <- glColorRaw
  <- iris_Color` атрибут (`105.vsh:433-435`, `vec4 glColor = vec4(1.0f)` 357).
- При lmforce математика света ярко-положительна (lightmapXM≈27 × blocklightCol),
  но MAIN=0. Нулевой glColor — единственная одноточечная причина, совместная с
  обоими фактами. Нулём даёт либо незадействованный/незаписанный атрибут (GL отдаёт
  0), либо несовпадение writer/VAO-офсета в нашем XHFP (STRIDE 44).
- По архивам: биндинги COLOR=1 с обеих сторон, UNSIGNED_BYTE x4 normalized —
  mismatch НЕТ (iris-ref). Значит если вина подтвердится — дело в нашем
  writer/VAO, не в точке биндинга. BSL светится (скрин 2) — либо BSL не ест
  glColor, либо... эксперимент рассудит независимо от этого.
### Эксперимент (билатерал)

- `SodiumTerrainTransformer.FORCE_GLCOLOR_ONE=true`: `gl_Color->iris_Color`,
  затем все reference-expressions `iris_Color -> vec4(1,1,1,1)` (только чтения;
  декларация атрибута и `glColor*` варьирующие пака не тронуты).
- `[BUILDSTAMP]` расширен: `glcolor={} camerapos=live` (урок: camerapos-билд был
  неразличим в логе — больше так не делать).
- Kill: светло → доставка iris_Color=0 (чинить writer/VAO, снимать force);
  темно → glColor невиновен (следующие: darknessLightFactor, composite).

## 2026-09-13 — UNIVAL-вердикт: cameraPosition=(0,0,0), остальное sane (FIX DEPLOYED)

### Факт (источник: [UNIVAL] сессии 01:28, terrain)

`skyColor=(0.44,0.61,0.93)` жив, `cameraPosition=(0,0,0)`, `worldTime=0`,
`timeAngle/sunAngle/blindness/rainStrength/fogColor=NOLOC` (ожидаемо: локалы
пака или неиспользуемые — не баг). Статика жизненного цикла трекера проверена
целиком и вся «корректна» (хук require=1, onNewFrame вызывается, тот же инстанс
нотифаера, аплоад per-frame через COUNTER) — но GL говорит 0. Единственная
дыра: значение зависит от цепочки notifier→tracker→upload, любое звено молча
держит нули инициализации.
### Фикс (билатерал, задеплоен 02:02:58)

- `CameraUniforms.addCameraUniforms`: `cameraPosition/previousCameraPosition/
  eyeAltitude` переведены на прямые live-риды (`getUnshiftedCameraPosition`,
  без трекера/нотифаера). Kill: cameraPosition жив в GL → виноват lifecycle
  трекера (чинить его); всё ещё ноль → виноват путь аплоада.
- Цена: потерян floating-origin shift >30000 и 1-кадровый лаг previous (на
  обычных координатах нерелевантно; вернуть вместе с lifecycle-фиксом).
- Протокол: рестарт → `[UNIVAL] cameraPosition=(x,y,z)` + визуал (тени/VL/вода
  должны ожить разом — все ели из cameraPosition).

## 2026-09-13 — NORMALVIEW DEPLOYED 17:50:17 (бисекция §1: normalM вместо store)

- Мотивация: BSL светится => базовые атрибуты (включая LIGHT slot 3) текут =>
  lmCoord-view избыточен. Открыт только расширенный блок 5-9, который BSL не
  нужен, а Complementary без него гибнет (NdotLM=0 => день-чёрный по
  mainLighting:591; ночью shadowTime->0 член гаснет сам => серое на lmforce).
- `color.rgb *= finalDiffuse;` -> `gl_FragData[0] = vec4(normalM*0.5+0.5, 1.0);
  return;` (normalM — значение, которым реально пользуется DoLighting;
  file-scope varying, виден в точке якоря). Только GBUFFER_SOLID.
- Kill: NORMAL-MAP COLORS => блок 5-9 ЖИВ (§1 DEAD, дальше хвост);
  ЧЁРНЫЙ => normal=0 => блок МЁРТВ (свитч: дескриптор совпал побайтово,
  defaultRequire=1 зарегистрирован => остаются порядок/врайтер).
- Проверки к разбору архитектора (свои, сегодня): дескриптор
  `createChunkRenderBackend(RenderDevice,SodiumGameOptions,ChunkVertexType)`
  совпадает с @ModifyArg (Relictium source:315-317); lastCameraPitch/Yaw
  СУЩЕСТВУЮТ в source (:58) и в жаре (javap) => §3.2(a) неверен, @Shadow не
  трогать; FORKCLIP applied (лог replaced x17) => §4.1 неверен, не снимать;
  порядок pipeline->флаг->setWorldAndLoadRenderers->initRenderer выверен
  (PipelineManager:61-67); Relictium issues локально отсутствуют (шаблоны
  пустые, CHANGELOG 0, TODO только PBR), но дерево грязное (чужие правки
  4 файлов + логи) — не откатывать молча, спросить юзера.
- Протокол шага 0 (см. agent-handoff план): рестарт → Complementary БЕЗ
  переключений, ДНЁМ, 30с → `[DRAWPROG]` + `[FINALVIEW]` + скрин.

## 2026-09-16 — Вылет 22:32 разобран: NPE-каскад, НЕ первопричина (FIX VERIFIED 22:49)

### Факт (источники: crash-2026-09-16_22.32.53-client.txt + mc-source World.java)

- Стек: `World.getSkyColorBody:1487 <- WorldProvider.getSkyColor:463 <-
  EntityRenderer:1723/1273/1259/1062`. Точный NPE: null camera entity
  (`entityIn.posX`, гарда на параметр нет; mc-source: метод начинается ~1624,
  дрейф номеров снапшота!). Чисто ванильные фреймы, Mixin-метаданных нет.
- Это КАСКАД вылета 22:32 (отравленный DRAWPROB-дескриптор → NoClassDefFoundError
  chunk-бэкенда → полусобранный рендер → кадр с null renderViewEntity → NPE).
  Не первопричина, отдельного фикса не требует.
### Верификация фикса (сессия 22:49:41-22:53:01, билд 22:40:21)

- 0 mixin-ошибок, 0 крашей, чистый выход (`Stopping!`). Пак один (Unbound).
- `[DRAWPROG] draw prog=16 fb=319` ×26 константа — зонд встал, рисует 16.
- `[TERRAIN PROG]` 30 штатно (16 terrain / 19 water), FORKCLIP replaced,
  FINALVIEW normalM inserted. `[TERRAIN FB]/[READBACK] err=0/glErr=0`.
- Следующий шаг — вердикт normalM (экран vs normal-цвета) + §1 (extended switch).

### Факт (источник: log-probe сессии 22:32)

- `Invalid descriptor on ...iris$logDrawProgram... Expected
  (L...CommandList;...lists/ChunkRenderListIterator;...ChunkCameraContext;... )V
  but found (LObject;...)V` → MixinApplyError → то же отравление класса →
  NoClassDefFoundError → краш (NPE getSkyColorBody в репорте — вторичен, мир
  рендерился в битом состоянии). Сессия мертва до BUILDSTAMP (ни один зонд).
- УРОК: при ЯВНОМ method-дескрипторе Mixin 0.8.7 валидирует СИГНАТУРУ ХЕНДЛЕРА
  против него (Object-расширение НЕ прокатывает — в отличие от match-by-name,
  где сужение допустимо). Зафиксировано комментом в миксине.
## 2026-09-16 — DRAWPROG-краш 22:32: handler-сигнатура Object ≠ descriptor (FIX DEPLOYED 22:40:21, разбор см. выше)

## 2026-09-16 — DRAWPROG-краш 16:06:29: дескриптор из сорса ≠ jar (FIX DEPLOYED 21:49)

### Факт (источник: log-probe сессии 16:05 + javap relictium-1.2.0.jar)

- `Critical injection failure: iris$logDrawProgram could not find targets
  render(.../gl/device/CommandList;.../render/chunk/ChunkRenderListIterator;...)`
  → затем `NoClassDefFoundError: MultidrawChunkRenderBackend` → краш-репорт
  16:06:29. Упавший миксин отравил класс (первое использование после failed
  apply = NoClassDefFoundError). Сессия мертва целиком (ни BUILDSTAMP, ни
  TERRAIN PROG, ни SHADOW — только SHADOWCFG из другого конфига).
- Причина: в дескрипторе пропущен пакет `.lists`:
  real = `render/chunk/lists/ChunkRenderListIterator`
  (javap deployed-jar; сорс iris-ref дал имя без пакета — я угадал неверно).
- УРОК-ПРОЦЕСС (второй случай после @Shadow pitch/yaw): дескрипторы миксин-
  целей — ТОЛЬКО из javap DEPLOYED jar, никогда из сорс-деревьев (дрейфуют!).
  Зафиксировано комментом в миксине.
### Фикс (задеплоен 21:49:22)

- Дескриптор исправлен на `.../render/chunk/lists/ChunkRenderListIterator;`.
- Протокол: рестарт → мир (Complementary, день, без переключений) → 30с →
  лог-probe `[DRAWPROG]` + скрин. Отсутствие `Mixin apply failed` = зонд встал.

### NIGHT как ключ (источник: юзер: «на скриншотах ночь»)

- Все «текстурные серые» кадры — НОЧЬ + lmforce-fullbright: это ОЖИДАЕМЫЙ вид
  (форсированный блочный свет ночью), не парадокс и не второй рисовальщик.
  Чёрные кадры — день. Убийца зависит от времени суток (sunVisibility2 →
  shadowTime → GetShadow по H1-пустой карте + хвост) — зафиксировано в Q6
  (`docs/questions-for-architect.md`).
- LMCOORD-VIEW (жёлтый) на экране не появился при verified-сессии (рестарт 15:09
  > деплой 14:59:50, BUILDSTAMP с finalview=true, inserted 4x, 0 NOT FOUND):
  экран текстурный, ридбек серый 0.45-0.55. Константа не видна => разводка
  bind→draw под подозрением (DSA-расcинхрон? порядок в
  `MixinChunkRenderShaderBackend:172-204`?).
- Ридбек-зонд ВЕРИФИЦИРОВАН: `[TERRAIN FB] attachedTex==colortex0Main`
  (drawFb 318 tex 80==80; второй набор 323/81=ALT — вероятно TRANSLUCENT-конец
  того же хука; ping-pong MAIN/ALT при смене пака: эпохи 80/81→65/66).
  Дампы = PRE-Overrides (vsh:448 оригинальный клип, vsh:155 форс 240 есть).
### DRAWPROG-зонд (задеплоен 15:40:19)

- `MixinMultidrawChunkRenderBackend`: @Inject в Relictium
  `MultidrawChunkRenderBackend.render(CommandList,ChunkRenderListIterator,
  ChunkCameraContext)` (сигнатура от iris-ref), HEAD, remap=false; лог
  CURRENT_PROGRAM+DRAW_FBO+VAO 1/300 (`[DRAWPROG]`). Relictium сам программ не
  биндит в render (только `begin:93-123`).
- Kill: drawn==16 → программа 16 правда рисует (пересмотреть константу);
  drawn==OTHER → опознать владельца (stale-пак? sodium-default? shadow?).
- Протокол: рестарт → мир (Complementary, БЕЗ переключения паков!) → 30с ДНЁМ →
  лог-probe `[DRAWPROG]` + скрин.
### Бриф архитектору

- `docs/questions-for-architect.md` дописан: Q6 — контекст, проверенное
  (файлы+строки), 4 открытых вопроса (разводка bind→draw; NOLOC-флипы;
  0.48-neutral/ping-pong MAIN/ALT; ночь-vs-день + GetShadow по пустой карте),
  подсказки где смотрел. Читать вместе с evidence-log за 13.09.

## 2026-09-23 22:05 — DEBUGVIEW void-return bug (DEAD probe, root cause found)

Hypothesis "normals view never ran" — **DEAD, wrong**. The view DID run and compiled.
The anchor `color.rgb *= finalDiffuse;` lives INSIDE `DoLighting()`, which is oid. A
trailing `return;` exits only DoLighting; `main()` then executes `gl_FragData[0] = color;`
(pack program/gbuffers_terrain.glsl:336) and overwrites the probe output. Every
DEBUGVIEW/FINALVIEW probe that logged "inserted/active" was a silent no-op. The
old "stale build" theory for the 09-16 FINALVIEW paradox was wrong; same bug.
Fix: hook the final store in main() instead (regex, whitespace-insensitive).
Corollary (verified in code): the override->bind->draw path is CORRECT — drawn output
matched the program's real output in every session.

## 2026-09-23 22:05 — drawSelectionBox / fixed-function between terrain and translucents

User: "semi-transparent pillars from blocks, only when crosshair is on a block".
That is the BLOCK SELECTION OUTLINE. EntityRenderer.renderWorldPass (MCP 1.12.2):
terrain layers at 1381-1387, entities 1400, **drawSelectionBox 1415**, block-damage
1428, particles 1436-1440, weather 1447. drawSelectionBox (RenderGlobal:1989) is
FIXED FUNCTION: GlStateManager.disableTexture2D(), POSITION_COLOR, depthMask(false),
Tessellator.draw() — no own shader. With gbuffers_terrain still bound (or g-buffer FBO
still the draw target), the outline goes into the g-buffers and the composite smears
it. Explains pillars + big square + radial-gradient plane. Fix direction: ensure
Program.unbind() + main FBO restore before the fixed-function block.

## 2026-09-23 22:05 — dead mixins on vendored LevelRenderer stub (compiled only)

`src/main/java/net/minecraft/client/renderer/LevelRenderer.java` is a 52-line STUB
(every method empty / returns null). Mixins with `@Mixin(LevelRenderer.class)` hit it
and are DEAD at runtime: `sky/MixinLevelRenderer_SunMoonToggle` (also logs 2 refmap
warnings: Tessellator.end unmappable), `fabulous/MixinDisableFabulousGraphics`.
`fantastic/MixinLevelRenderer` targets RenderGlobal but its body is EMPTY.

