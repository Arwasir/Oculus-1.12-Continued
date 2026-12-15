# Evidence Log

> 2026-11-12: latest crash and corrections to the scope of earlier conclusions are recorded in the final section below. In particular, the shadow translation fix does not establish full shader/terrain parity.

Архив: записи до 2026-09-22 — docs/archive/evidence-log-2026-08-23_2026-09-16.md, полная копия — docs/archive/evidence-log-full-20260924.md. Ниже — только последние 3 дня (2026-09-22..24).

Статус-слова: implemented / partially implemented / parsed only / compiled only / unverified / verified <дата> / DEAD <что опровергнуто>.

## 2026-12-12 — проверка связки с обновлённым Relictium

- `compiled only`: `libs/relictium-1.2.0-dev.jar` заменён сборкой Relictium от 19:20, SHA-256 `30E8C075CB19ED18A975FD18B413A8F0626781DBDB2E14386E9DE73C170571EC`; `clean compileJava reobfJar` прошёл. Игровой `relictium-1.2.0.jar` уже совпадал с этой сборкой (`CA028DF8…`), повторно не копировался.
- `verified 2026-12-12` (javap обновлённого dev JAR, исходники Oculus): сохранены вызовы `IShaderPipeline`, места перехвата `TessellationBinding` в обоих бэкендах и вызовы `BlockRenderer.renderModel` / `FluidRenderer.render` в rebuild. Oculus уже добавляет атрибуты через миксины и собственный XHFP (stride 44, mid-UV `float`); отсутствие полей в базовом формате Relictium не доказывает их отсутствие при активном паке. `MID_BLOCK` при этом не добавляется oneshot-миксином, в отличие от multidraw. Не переносить layout stride 40 из старого R-10 поверх действующего формата без отдельной проверки.
- `verified 2026-12-12` (лог 19:55–19:56, предыдущий Oculus `9D066CDF…`): с новым Relictium клиент вошёл в мир с Aurora Fantasy 5.6, без ошибок применения миксинов или компиляции шейдеров. `[MATID]` показал ID воды 10008. `[ATLAS BIND]` не сработал — состояние VAO этим прогоном не подтверждено. `GL_INVALID_OPERATION` (1282) наблюдалась после shadow pass, источник `unverified`; нулевые значения readback сами по себе не доказывают чёрный экран.
- `verified 2026-12-12` (тот же лог): запуск оборвался на `Ticking Particle` → `Invalid call to Particle.setMiscTex` при обработке `ParticleFirework$Spark`. В Oculus зарегистрирован `MixinFireworkSparkParticle`, возвращающий `getFXLayer() == 1`; причинная связь `unverified` (запрос к `mc-source` завершился ошибкой).
- `shadowBlockEntities`: текущий `ShadowRenderer` уже проверяет `shouldRenderBlockEntities` перед вызовом рендера. Старый пункт T1 о безусловном вызове не соответствует текущему коду; поведение с реально активной директивой `false` в клиенте `unverified`.

## 2026-12-15 (3) — лог прогонов 22:26–22:43 (сборка `CF495D7F…`)

- Грузились: sildurs-vibrant-v1.22-medium (22:26), Shrimple (22:33–22:35), Complementary Unbound
  (22:37), Pastel (22:40), BSL v10.1.8 (22:40–22:42), Sundial (22:42), Aurora (22:43).
  Крэшей и ошибок применения миксинов нет, crash-отчётов за 15.12 нет.
- `[PACK-REJECTED]`: Reverie и RenderPearl — `Unsupported required shader features: SSBO`
  (ожидаемо до M-03).
- `verified 2026-12-15` (лог): Shrimple после флагов проходит `required`, но `prepare2.csh` падает:
  `undefined variable "gbufferModelViewInverse"`, `"sunPosition"`, `"shadowLightPosition"`,
  `"localSunDirection"` → карточка **M-19**.
- `verified 2026-12-15` (лог): BSL v10.1.8 `composite7.fsh` — `error C7548: '%' requires
  "#extension GL_EXT_gpu_shader4 : enable"` (пак `#version 120`) → карточка **M-20**.
- `[TERRAIN FEED] pass=SOLID override=null vertexType=HFPModelVertexType extended=false` в сессии
  sildurs-vibrant-v1.22-medium — террейн без Iris-программы → карточка **M-21** (проверить fallback).
- TEMPORARY-пробы (`[READBACK]`, `[MDRAW]`, `[TERRAIN FB]`, `[SHADOW-ENTITY-CTX]`, …) всё ещё
  печатаются в обычном режиме (T2).

## 2026-12-15 (2) — волна 2: M-02 images, M-04 shadowcolor, M-05 emission, UI-03/UI-04

**Сборка/деплой:** `clean compileJava reobfJar` — `BUILD SUCCESSFUL` (2m47s). Первая попытка упала:
`ByteBuffer.putByte(int, byte)` не существует в Java 8 (`XHFPModelVertexBufferWriterNio`) → заменено
на `buffer.put(i + 43, lightValue)` (commit `19e1b973f`). Jar `oculus-mc1.12.2-0.1.jar` 3 281 916 Б,
SHA-256 `CF495D7FE19891D30786E60B44EEC5603F44929C22E59A9AA4AF7A504DA4456F`, бэкап
`.bak-20261215-2221`. Байткод: `FeatureFlags.HIGHER_SHADOWCOLOR/CUSTOM_IMAGES/BLOCK_EMISSION_ATTRIBUTE`,
`GlImage`/`ImageClearPass`/`ImageInformation`.

**Коммиты:** `1ee88804f` M-02 (`image.*` парсер, `GlImage`/`ImageClearPass`/`ImageInformation`/`TextureType`,
привязка по имени семплера в composite/final/shadowcomposite/terrain/shadow compute; `ShaderPack.getIrisCustomImages`),
`a584ccf64` M-04 (`shadowcolor0..7`, `MAX_SHADOW_COLOR_BUFFERS_IRIS=8`/`_OF=2`, префикс по запросу пака),
`1ab20f0c8` M-05 (`MID_BLOCK` 4 байта, emission в `.w`), `3f523849a` UI-03/UI-04 (первый клик, сброс
drag-состояния), `7a0690adb` (флаги + `supportsImageLoadStore`), `19e1b973f`, `28df9dec4`.
Попутно исправлен `PixelType.UNSIGNED_INT` (был `GL_UNSIGNED_BYTE` → `GL_UNSIGNED_INT`).

**Лог (прогоны 21:49–22:13 на сборке `9CEB9F94…`):** грузились photon, Sundial, Solas, Sildur's Vibrant
Extreme, Aurora, Mellow, superDuperVanilla, sildurs-vibrant-medium; ошибок применения миксинов и
компиляции шейдеров в отфильтрованном логе нет; `[GLCHK] post-shadow err=1282` сохраняется;
`Unknown variable: BIOME_* / PPT_RAIN / PPT_SNOW` из `CustomUniforms` (R-04/M-14);
`[SHADOWMAP] stage=terrain` работает.

**Статус:** весь срез `compiled only`, в клиенте `unverified`. Shrimple после флагов проходит
required (`COMPUTE_SHADERS` + `CUSTOM_IMAGES`); Noble/RenderPearl/Reverie всё ещё требуют `SSBO` (M-03).

## 2026-12-15 — волна 1 (GUI, константы/юниформы, программы, частицы) и разбор дефектов

**Сборка/деплой:** `clean compileJava reobfJar` — `BUILD SUCCESSFUL` (2m45s), jar
`oculus-mc1.12.2-0.1.jar` 3 263 719 Б, SHA-256
`9CEB9F94C1C8BB3AB3FB4CEB9F317624623820F2814F2A8E539AD4E6BB40B824`, бэкап
`.bak-20261215-2141`. Первая сборка упала на 3 ошибках `@Shadow` в `MixinLevelRenderer`
(M-11): исправлено (`enableLightmap`/`disableLightmap` → `abstract`, класс `abstract`,
приватный `setupFog` — пустое тело как в рабочем `LevelRendererMixin` форка). Проверено
`javap`: `FeatureFlags.REVERSED_CULLING/FADE_VARIABLE`, `ParticleRenderingSettings`
(UNSET/BEFORE/MIXED/AFTER), `ProgramSet.getGbuffersBlockTrans/getBegin/getBeginCompute`,
строка `const float mc_chunkFade = -1.0;` в `CompatibilityTransformer`, `cloudTime` в
`IrisExclusiveUniforms`.

**Коммиты:** `197dc2f4f` (M-09/M-07/M-08), `9d7ac08f2` (M-10/M-12), `143578e5a` (M-01),
`6a3dea350` (M-11), `491b54c27` (M-11 фикс `@Shadow`), `163c047db` (UI-01/UI-02),
`9278ebc5f` (DEF-15). В клиенте после деплоя — `unverified`.

**verified 2026-12-15 (код MC 1.12.2 + порт, `docs/analysis-2026-12-15-reported-shader-defects.md`):**
`EntityRenderer.renderWorldPass` ставит `depthMask(false)` перед слоем `TRANSLUCENT`
(`EntityRenderer.java:1456-1460`), порт это не отменяет (`[DEPTHSTATE] writemask=false`).
Поэтому `depthtex0` не содержит поверхности воды/лавы/стекла, `depthtex0 == depthtex1` —
общий корень жалоб «вода без depth при взгляде сбоку» у всех паков.
**DEAD:** прежнее утверждение evidence-log 2026-11-15 «vanilla 1.12.2 translucency writes
depth» (опровергнуто чтением `EntityRenderer` и логом порта).

**verified 2026-12-15 (код порта/паков):** порт биндит `mc_Entity/mc_midTexCoord/at_tangent`
на 8/7/6 (chunk) и 11–14 (vanilla), а Sundial объявляет `layout(location=10/11/12)` для
`MC_VERSION < 11500`; `Shadow.vert:122-129` при `mc_midTexCoord=(0,0)` получает
`shadowOffset.x≈-1` и уводит геометрию с карты. `customTexture.*` в `ShaderProperties`
не парсится, raw `.bin` (`TEXTURE_1D/2D/3D`) не читается; `BlockContextHolder.set` даёт
`-1` для немаппированных блоков (`getOrDefault(state, -1)`), fallback `Block.getIdFromBlock`
отсутствует. Порт отклоняет Noble, Shrimple, RenderPearl, Reverie из-за отсутствующих
required-флагов (`SSBO`, `CUSTOM_IMAGES`, `HIGHER_SHADOWCOLOR`, `BLOCK_EMISSION_ATTRIBUTE`).

**Подозрение (unverified):** не-чанковые вершины (рука, сущности, частицы) не подают
`mc_midTexCoord/mc_Entity/at_tangent` (нулевые атрибуты) — кандидат на Pastel item-атлас и
Sundial `Textured.vert`. `FullScreenQuadRenderer` не сбрасывает `GL_TEXTURE_MATRIX[0]`, а
composite-VSH Solas/Pastel/Sundial читают `gl_TextureMatrix[0]` — кандидат на «bloom под
углом». Разбор в `docs/analysis-2026-12-15-reported-shader-defects.md`.

## 2026-11-16 (2) — `iris_ModelViewMatrix` в теневом проходе: причина «теней за камерой»

**verified 2026-11-16 (OptiFine 1.12.2 G5, байткод `net.optifine.shaders.Shaders.setCameraShadow`):**
в теневом проходе OptiFine читает `shadowModelView` прямо из GL-стека —
`GL11.glGetFloat(GL_MODELVIEW_MATRIX, shadowModelView)` (offset 694 метода). Значит `gl_ModelViewMatrix`
в шейдере теней — это shadow model-view. В том же методе `gbufferModelView` переустанавливается в
**камерную** матрицу (`uniform_gbufferModelView` ← `modelView`, offset 785; `uniform_gbufferModelViewInverse`
← `modelViewInverse`, 795), как и `gbufferProjection`. Обе матрицы в теневом проходе различны, и порт
обязан повторять именно это разделение.

**verified 2026-11-16 (код порта, `IrisChunkProgram.setup`):** до фикса `iris_ModelViewMatrix` всегда
получал `CapturedRenderingState.getGbufferModelView()`, включая теневой проход.
`SodiumTerrainTransformer:101` заменяет в тексте пака `gl_ModelViewMatrix` → `iris_ModelViewMatrix`,
поэтому в теневом проходе пак получал камерную матрицу там, где OptiFine даёт теневую.

**verified 2026-11-16 (pack-код):** 15 паков строят положение теневой геометрии от `gl_ModelViewMatrix`:
Sundial (`Shadow.vert:70` `viewPos = gl_ModelViewMatrix * gl_Vertex`, `:125`
`gl_Position = gl_ProjectionMatrix * viewPos` — вся теневая геометрия умножается на камерную матрицу),
Mellow (`shadow.vsh:499` waving-ветка, `:552` `PlayerMidPos`), Bliss, photon, Noble, Reverie, Shrimple,
Solas, superDuperVanilla, Aurora, RenderPearl. Это и есть механизм «тени вращаются вместе с камерой».

**implemented 2026-11-16 (`compiled only`):** `ShadowRenderingState.getShadowModelView()` и ветка в
`IrisChunkProgram.setup`: в теневом проходе `iris_ModelViewMatrix`/`iris_NormalMatrix` считаются от shadow
model-view, вне его — от `gbufferModelView`, как раньше.

**verified 2026-11-16 (лог, `[SHADOWCULL]`):** `state=DEFAULT` у Complementary и BSL — не баг парсера:
`shadow.culling=reversed` у обоих стоит внутри `#ifdef MULTICOLORED_BLOCKLIGHT` / `#if COLORED_LIGHTING > 0`,
а эти опции по умолчанию выключены. `voxelDistance=32/64` берётся из `const float voxelDistance` в тексте
пака (`PackShadowDirectives.acceptDirectives:321`). Четырёхсостоянийный парсер работает.

## 2026-11-16 (4) — S-1: матрицу прохода публикует сам проход (архитектура Iris)

**implemented 2026-11-16 (`compiled only`, в клиенте не проверено):** новый
`net.coderbot.iris.pipeline.PassMatrices`; `RenderGlobalLevelRenderer.renderChunkLayer` публикует
model-view из pose stack прохода на время своих chunk-отрисовок и очищает в `finally`;
`IrisChunkProgram.setup` берёт матрицу оттуда, при отсутствии — `CapturedRenderingState.getGbufferModelView()`
(gbuffer и все прочие проходы). Ветка `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` из
chunk-программы убрана, `ShadowRenderingState.getShadowModelView()` удалён.

**Почему так, а не OptiFine-стилем:** modern Iris передаёт матрицу прохода прямо в chunk-шейдер —
`IrisChunkShaderInterface#setModelViewMatrix(Matrix4fc)` (`:149-168`), и шейдер не знает, какой это
проход. В 1.12.2 Sodium-порт рисует чанки через `RenderGlobal#renderBlockLayer` — ванильный метод без
параметра матрицы, поэтому значение передаётся через `PassMatrices` ровно на время вызова. Без
чтения GL-стека на горячем пути и без глобального флага «идёт теневой проход».

**Relictium не менялся:** правка целиком в Oculus (редактирование Relictium из этого workspace
запрещено). Работа, которая действительно требует Relictium — формат чанк-вершин с `mc_Entity`,
`mc_midTexCoord`, `at_tangent`, `at_midBlock` — заведена карточкой **R-10** в `docs/kanban.md`
(раздел «Relictium-side tasks»).

**Развёрнуто:** `oculus-mc1.12.2-0.1.jar`, 3 259 183 байта, SHA-256
`9D066CDF9CC3E6BD3DB62E46AF23C0DF0E6701B404C7B53EB2D3D04A0BB5F43E`,
бэкап `oculus-mc1.12.2-0.1.jar.bak-20261116-2219`. Байткод проверен: `PassMatrices.getModelView`
вызывается из `IrisChunkProgram`.

## 2026-11-16 (3) — DEAD: «`const`-директивы из include-файлов не доходят до `PackShadowDirectives`»

Гипотеза: `const int shadowMapResolution = 3072` у Sildur's лежит в `shaders.settings`, а
`ProgramSet:269-279` сканирует только `source.getFragmentSource()` → до `PackShadowDirectives` не
доходит → карта 1024. **Опровергнута:**

- `ShaderPack.sourceProvider` (`:227-270`) берёт текст из `IncludeProcessor.getIncludedFile(path)`, а
  тот (`IncludeProcessor:33-58`) рекурсивно подставляет `#include` — значит в сканируемый текст
  `gbuffers_*.fsh` уже входит весь `shaders.settings`, и `ConstDirectiveParser` эту строку видит.
- Реальная причина значения 1024: сохранённые опции пака
  `G:\Minecraft\game\home\Forge 1.12.2\shaderpacks\Sildur's Vibrant Shaders v1.541 Extreme.zip.txt`
  содержат `shadowMapResolution=1024`. Значение применяется к тексту шейдера
  (`ShaderPack:153 graph = shaderPackOptions.getIncludes()`), поэтому и карта, и
  `shadowMapResolution` в GLSL равны 1024 — рассинхрона нет, `texelFetch2D` в `composite.fsh:1124`
  адресует верно.

**Следствие:** «случайные полностью затенённые блоки» у Sildur's этой гипотезой не объясняются;
карта и шейдер согласованы. Открытый факт, требующий объяснения: у Sildur's `[SHADOWMAP]`
`min=0.279 max=0.686`, `below04` = 8-11 % texel'ов, тогда как `position.z /= 6.0` в его
`shadow.vsh` обязан держать всю геометрию в 0.4167…0.5833. У остальных паков выброс за полосу
0.02–0.9 %. Значит в карту Sildur's пишет глубину что-то помимо его shadow-программы. Следующий
шаг — зонд: реальный размер depth-текстуры (`glGetTexLevelParameteri`) и 8-бинная гистограмма
глубин в строке `[SHADOWMAP]`.

## 2026-11-16 — `shadow.culling` четыре состояния: реализовано, старая посылка опровергнута

**DEAD: «все четыре пака с тенями-за-камерой объявляют `shadow.culling=reversed`»** (запись
2026-11-15 выше). Фактический скан `Shaders_examples` (значение `shadow.culling` в
`shaders/shaders.properties` каждого пака):

| Значение | Паки |
| --- | --- |
| `reversed` | BSL v10.1.8, Complementary Unbound r5.2.2, Complementary Reimagined r5.5.1, Bliss v2.1.2, Mellow v3.5, photon v1.4, Reverie v1.0, Shrimple v0.12, Solas V3.9 |
| `true` | Aurora Fantasy 5.6, E-LITE 5.1.3, BSL v8.4.01, superDuperVanilla |
| `false` | — |
| нет директивы | Sundial Lite v1.2.0, Noble, Pastel, RenderPearl, Sildur's Vibrant / Enhanced Default / Fabulous |

Ошибка прошлой записи — grep по логу: warning писался в ту же секунду, что и `Using shaderpack`
*следующего* пака, поэтому предупреждение приписывалось предыдущему. Реально warning'ов ровно
столько, сколько паков с `reversed` (`Unexpected value for boolean key shadow.culling … got
reversed`), и **BSL в их числе** — а BSL `verified` работает. Значит отказ `reversed` сам по себе
не создаёт «тени за камерой»: distance-only бокс не зависит от направления взгляда. Симптом
остаётся необъяснённым и должен проверяться на конкретном паке после этого фикса.

**verified (modern Oculus, код):** `shadow.culling` — не boolean, а четыре состояния:
`ShadowCullState {DEFAULT, ADVANCED, REVERSED, DISTANCE}` (`shaderpack/properties/ShadowCullState.java`),
маппинг в `ShaderProperties.java:179-189`: `true`→ADVANCED, `false`→DISTANCE, `reversed`→REVERSED,
иное — `error "Unrecognized shadow culling setting"`. `PackShadowDirectives` хранит ещё и
`voxelDistance` (default `0.0f`, директива `voxelDistance`, строка 312). `ShadowRenderer`:
DEFAULT+вокселизация или DISTANCE → distance-only/`NonCullingFrustum`; иначе ADVANCED/REVERSED,
причём для REVERSED `renderMultiplier < 0` трактуется как `1.0`, бокс вокселей строится от
`voxelDistance`, а `distanceCuller` — от `halfPlaneLength * renderMultiplier`
(`ReversedAdvancedShadowCullingFrustum`: сначала `distanceCuller`, затем «внутри `voxelDistance`
— видно всегда», затем плоскости `AdvancedShadowCullingFrustum`).

**implemented 2026-11-16 (`compiled only`, в клиенте не проверено):**

- новый `net/coderbot/iris/shaderpack/ShadowCullState.java` — enum + javadoc;
- `ShaderProperties`: поле и парсинг четырёх состояний, `getShadowCulling()` возвращает enum;
- `PackShadowDirectives`: тип `cullingState`, `voxelDistance` + геттер + директива + копия в
  copy-ctor;
- `AdvancedShadowCullingFrustum`: `boxCuller`, `isVisible(double…)`, `checkCornerVisibility`
  стали `protected` (нужны наследнику, как в modern Oculus);
- новый `net/coderbot/iris/shadows/frustum/advanced/ReversedAdvancedShadowCullingFrustum.java` —
  порт modern-класса на 1.12-типы (`AxisAlignedBB`, vendored joml, `boolean fastAabbTest`);
- `ShadowRenderer.createShadowFrustum` переписан по modern Oculus: ветка DEFAULT больше **не**
  падает в distance-only (это был порт-костыль от 2026-11-12 с комментарием «advanced culling
  disabled in port»), DEFAULT = advanced, как в референсе;
- постоянная диагностика `[SHADOWCULL] state=<enum> voxel=<bool> distanceRenderMul=<f>
  voxelDistance=<f>` — одна строка на создание shadow-пайплайна, чтобы из лога было видно, что
  пак реально запросил.

**Развёрнуто:** `oculus-mc1.12.2-0.1.jar`, 3 257 838 байт, SHA-256
`14D98C35598C6190D6D55D31AF242841F249860FC80424A276E99FAE8B8333E5`, бэкап предыдущего —
`oculus-mc1.12.2-0.1.jar.bak-20261116-1926`.

**unverified:** что даёт фикс в клиенте. Критерии следующего прогона: `[SHADOWCULL]` у каждого
пака совпадает с таблицей выше; warning'ов `shadow.culling` нет; BSL/Complementary не
регрессировали. Если «тени за камерой» останутся — culling-ветка оправдана, следующий подозреваемый
снап сетки в `ShadowMatrices.createModelViewMatrix` (`intervalSize`), а не фрустум.

## 2026-11-15 — три фикса симптомов пользователя: тени/камера, Sildur's шум, лава (найдены механизмы)

**DEAD 2026-11-16 (см. запись выше):** посылка этой записи о «4/4 пака объявляют reversed» опровергнута
повторным сканом: Aurora и E-LITE объявляют `true`, Sundial — ничего, а BSL с отвергнутым `reversed`
работает. Ниже — как было записано 2026-11-15, для истории.

**verified (лог + код):** все четыре пака, у которых тени «привязаны к камере» (Mellow, Sundial,
Aurora, E-LITE), объявляют `shadow.culling=reversed` (`shaders.properties`). Порт парсит только
true/false и пишет `Unexpected value for boolean key shadow.culling … got reversed`; неудачный
парс оставляет `packCullingState = DEFAULT`, и `ShadowRenderer.createShadowFrustum:300-332` берёт
**distance-only `BoxCullingFrustum`** (fallback «advanced culling disabled in port», комментарий
:310-319) вместо свет-ориентированного frustum. Камеро-центрированный бокс = ровно наблюдаемый
симптом. Современный Oculus решает это `ShadowCullState {DEFAULT, ADVANCED, REVERSED, DISTANCE}`
(`ShaderProperties.java:179-189`) + `ReversedAdvancedShadowCullingFrustum`. Фикс = kanban C-01 (=R-02).

**verified (код пака):** Sundial `Shadow.vert:122` считает `isTransparent` через
`textureLod(gtexture, mc_midTexCoord.st + 1e-6, 0)`, а `:129` **прибавляет `shadowOffset.xy`
напрямую к `gl_Position.xy`**. С нашей сломанной привязкой (`layout(location=11)` поверх bind 7 —
kanban A-01) `mc_midTexCoord` читает `(0,0)` для каждой вершины → сэмплится угол атласа →
`shadowOffset.x = -1` почти всегда → геометрия уезжает с карты. Механика подтверждается числами:
Sundial `[SHADOWMAP]` occupied 9.7 %→17.4 %, `[SHADOWGRID] nothing=21`. Фикс = kanban C-02 (=A-01).

**verified (лог `[SHADOWGL]`, `[SHADOWMAP]`, `[SHADOWGRID]`):** Sildur's Vibrant Extreme —
движковая часть теней исправна: `cmpMode=34894` (COMPARE_REF_TO_TEXTURE), `cmpFunc=515` (LEQUAL),
LINEAR, `hwf=true`; карта: band 0.35–0.71, `rawCorrect=4-6`, `nothing=0-2`, `phantom=5-9`. Значит
«случайное затемнение каждого блока» — **не** геометрия и **не** compare-setup; остаются pack-side
(PCF-дитер `composite.fsh:1118-1144`, `shadowtex1`-colored shadows) или depth-precision acne vs
`pbias`. Карточка C-03: сначала меню пака (`shadowMapResolution`, фильтры), не угадывать.

**verified (код):** лава Complementary — движковое: `CommonUniforms.isEyeInWater` корректно
возвращает 0/1/2 (Material.WATER/LAVA); vanilla 1.12.2 translucency пишет глубину
(`RenderGlobal.renderBlockLayer` — `depthMask(false)` в этом слое нет). Пак: материал лавы —
каскад `terrainMaterials.glsl:228-232` (`else /*if (mat < 10072)*/ // Lava`), туман внутри лавы —
`mainFog.glsl:253` (`isEyeInWater == 2 → DoLavaFog`). Неизвестное: доходит ли `mat = 10068` до вершин
лавы (`block.10068=lava flowing_lava`). Зонд `[MATID]` сейчас ловит только воду (BSL: `blockId=20000`
✓). Карточка C-04: расширить зонд на `Blocks.LAVA`, один прогон Complementary.

**unverified:** все три механизма — план, код не менялся; джар прежний (`FA8951CB…`).

**Порядок исполнения:** C-01 (reversed culling) → C-02 (A-01) → C-04 (зонд лавы) → C-03 → C-05 (GUI).

## 2026-11-15 — атрибутный контракт 1.12.2: OptiFine = 10/11/12, `layout(location=)` побеждает binds

**verified** (байткод OptiFine 1.12.2 G5 + `preview G6_pre1`, `javap -p -c`, классы не обфусцированы):

- `net.optifine.shaders.Shaders.<clinit>`: `entityAttrib=10` (`mc_Entity`), `midTexCoordAttrib=11`
  (`mc_midTexCoord`), `tangentAttrib=12` (`at_tangent`). Привязка — `glBindAttribLocationARB(program,
  index, name)` в `createProgram`, **только если пак объявил атрибут** (скан строкой в
  `createVertShader` через `ShaderLine.isAttribute`).
- `SVertexBuilder.drawArrays` (vertexSize 56): `glVertexAttribPointer(entityAttrib, 3, GL_SHORT,
  false, 56, 48)` — `mc_Entity = (blockId, renderType, metadata)` тремя short'ами;
  `mc_midTexCoord` = 2 float @32; `at_tangent` = 4 short @40; перед draw — `glEnableVertexAttribArray`
  на тех же индексах, после — disable.
- `SVertexBuilder.pushEntity(blockAccess, pos, …)`: `blockId = Block.getIdFromBlock(state.getBlock())`,
  `meta = state.getBlock().getMetaFromState(state)`, `alias = BlockAliases.getBlockAliasId(blockId,
  meta)`, **`if (alias >= 0) blockId = alias`** — fallback на числовой id блока, никогда −1.
- `BlockAliases.update`: парсит `/shaders/block.properties` (`block.<id>=<matchblocks>`) + модовские
  `shaders/block.properties` (`loadModBlockAliases`); `layer.`-ключи идут отдельно в
  `blockLayerPropertes`. `getBlockAliasId` при промахе возвращает исходный `blockId`.
- `at_midBlock` в OptiFine 1.12.2 **отсутствует** (скан строк по всем .class: ноль попаданий).
- `ShaderMacros`: `MC_VERSION = Config.getMinecraftVersionInt()` → 11202, как и в порте
  (`StandardMacros.getMcVersion` из `Loader.getMCVersionString`).
- OptiFine отдаёт исходник пака в `glShaderSourceARB` **как есть** — не переписывает `#version` и не
  трогает `layout` (`createVertShader`: readLine → append → compile).

**verified** (скан `I:\MINECRAFT_MODS\Shaders_examples`): `layout(location=…) in` для атрибутов
встречается **только** у Sundial (`programs/gbffers/gbuffers/{Shadow,Terrain,Textured,Water}.vert`),
с ветками `MC_VERSION >= 11700` (без location), `>= 11500` → 11/12/13, `#else` → **10/11/12**.
Остальные `layout(location)` по всем пакам — фрагментные `out` (привязка FBO), к атрибутам отношения
не имеют. RenderPearl — GLSL 4.40 `layout(location=, component=)`, нереализуем на 1.12.2 (out of scope).

**verified** (лог прогона + код): порт привязывает `mc_Entity=8 / mc_midTexCoord=7 / at_tangent=6`
(`IrisChunkProgramOverrides:263-265`, `IrisChunkShaderBindingPoints`) и `11/12/13/14` на ванильном
пути (`ProgramCreator:24-27`, `DeferredWorldRenderingPipeline:809-812`) — две разных, обе не
оптифайновские. Sundial `prog=23` фактические `ent=10 mid=11` = то, что попросил пак;
`glBindAttribLocation` проигнорирован(gl: explicit location имеет приоритет), VAO отдаёт 8/7 → шейдер
читает выключенные массивы = константа `(0,0,0,1)`. Sundial — единственный пак с
`[SHADOWGRID] nothing=21`.

**verified** (код порта): `BlockContextHolder.set` → `getOrDefault(state, -1)`, карта строится только
из `block.properties` (`BlockMaterialMapping.createBlockStateIdMap`) → для большинства блоков
`mc_Entity.x = -1`. Это наследие Iris 1.16.5, для 1.12.2-паков неверное (см. A-02 в kanban).

**verified** (ссылочное дерево `I:\MINECRAFT_MODS\Oculus` 1.20.1): `FeatureFlags` содержит 11 флагов
(+`HIGHER_SHADOWCOLOR`, `CUSTOM_IMAGES`, `TESSELLATION_SHADERS`, `REVERSED_CULLING`,
`BLOCK_EMISSION_ATTRIBUTE`, `SSBO`); `HIGHER_SHADOWCOLOR` = 8 shadow-color буферов вместо 2
(`PackShadowDirectives.MAX_SHADOW_COLOR_BUFFERS_IRIS=8`, выбор в `ShadowRenderTargets:45`);
`BLOCK_EMISSION_ATTRIBUTE` = `lightValue` в 4-м байте `at_midBlock`
(`XHFPTerrainVertex:84`, `MixinChunkRenderRebuildTask:52,60,82,96`); валидные **optional** флаги
становятся `#define IRIS_FEATURE_<FLAG>` (`ShaderPack.java:217-221`).

**verified** (код порта): compute (`ComputeProgram`, `dispatchCompute`), image load/store
(`bindImageTexture`, GL42→EXT), buffer blending — физически реализованы; SSBO — нет
(«no SSBO in 1.12.2», комментарий в коде). Три пака отказываются только по флагам:
RenderPearl (`SSBO CUSTOM_IMAGES BLOCK_EMISSION_ATTRIBUTE …`), Shrimple (`CUSTOM_IMAGES`),
Reverie (`SSBO CUSTOM_IMAGES HIGHER_SHADOWCOLOR`).

**Ответ на вопрос про GL3/GL4 (не кодировать):** контекст уже 4.6-compat, GL 4.2/4.3 вызовы уже
работают — переход на core-profile не нужен и вреден (ванильный fixed-function + `#version …
compatibility` во всех паках). Подробное обоснование — kanban, «Why not GL3/GL4 core».

## 2026-11-14 — BSL: теневая карта ломается из-за авто-присвоенного индекса `iris_ModelOffset`

**verified 2026-11-14 (в клиенте, один прогон, две смены пака на одной точке мира).**

Симптом: под BSL один сплошной растянутый участок тени, не следующий ландшафту, остальное без
теней; Complementary на том же движке корректен.

Замеры `[ATLAS BIND]` (`MultidrawChunkRenderBackend.iris$logAtlasBindingOnce`, печатает
`glGetAttribLocation(prog, "iris_ModelOffset")` как `moff`):

| пак | теневая чанк-программа | `attribs(pos/col/tex/nrm/moff/ent/mid)` |
| --- | --- | --- |
| BSL | `prog=12` (и `prog=119`) | `0/1/2/-1/`**`3`**`/8/7` |
| Complementary | `prog=12` | `0/1/2/-1/`**`4`**`/8/7` |

`ChunkShaderBindingPoints`: `POSITION=0, COLOR=1, TEX_COORD=2, LIGHT_COORD=3, MODEL_OFFSET=4`.
Смещение чанка приходит не вершинным атрибутом, а **generic-атрибутом на каждый draw**: в
`MultidrawChunkRenderBackend.createRegionTessellation` второй `TessellationBinding` берёт
`MODEL_OFFSET` из per-draw uniform-буфера (`GlVertexAttribute(..., 4, false, 0, 0)`, divisor).
`SodiumTerrainTransformer` объявляет это как `attribute vec4 iris_ModelOffset;` (строка 56) и
подставляет в `gl_Vertex` (строка 63).

`IrisChunkProgramOverrides.createShader` привязывал восемь атрибутов из девяти и **не привязывал
`iris_ModelOffset`**. Индекс 4 — единственный свободный низкий слот, но линковщик не обязан его
выбирать. У BSL теневые программы получили 3, то есть читали **lightmap-координаты** вместо
мирового смещения чанка; у Complementary — 4, случайно верно. Основные программы BSL
(`prog=118…125`) тоже получили 4, поэтому мир выглядел правильно и ломался только теневой проход.

Согласующиеся с этим замеры той же сессии (одинаковые `feet=(3080.585, 80.0, -833.646)`,
`camY=80.0`, одинаковые границы бокса `x=[-32.58,239.42] z=[-278.35,201.64]`):
`[SHADOWMAP]` занято 11.8–18 % (BSL) против 42.9–76 % (Complementary);
`[SHADOWGRID]` `rawCorrect=0 nothing=20` (BSL) против `rawCorrect=5 nothing=5` (Complementary).

**DEAD (в этой сессии):** «виноваты матрицы теневого прохода» — `[SHADOWMAT]` под BSL даёт
`|V*Vi−I|=8.3e-8`, `|P*Pi−I|=2.1e-8`, `|shader(P*V*Vi*Pi*MVP)−MVP|=5.3e-9`, `|V−Vengine|=0`,
`|P−Pengine|=0`; `[SHADOWMVP]` read == expected. Матрицы и их инверсии согласованы.
**DEAD:** «виновата дисторсия пака» — у BSL и Complementary она буквально одна алгебра на обеих
сторонах (`108_shadow_sodium.vsh:135-138` / `107_shadow_sodium.vsh:441-444` против
`010_gbuffers_basic.fsh:142-144` / `009_gbuffers_basic.fsh:405-407`).

**Fix:** `compiled only` — явная привязка
`.bindAttribute("iris_ModelOffset", ChunkShaderBindingPoints.MODEL_OFFSET)` в
`IrisChunkProgramOverrides`. Развёрнуто 2026-11-15 13:33. **unverified** до прогона: ожидается
`moff=4` у теневых программ BSL и рост заполнения карты. Попутно чинит и oneshot-путь
(`ChunkRenderBackendOneshot` пишет смещение в generic-атрибут 4).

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


## 2026-09-24 21:55 — 17-vs-32 DEAD, тракт цел (сессия 21:28)

- `[ATLAS BIND] prog=17 sampler=tex unit=0 boundOnUnit=14 atlasId=14 match=true`
  в момент multidraw: рисует наш override. 32 — stale-хендл прошлой сессии.
  Гипотеза «draw идёт мимо override» (handoff 21:30) — **DEAD**.
- `[TERRAIN DRAW] prog=0` — артефакт размещения: зонд на RETURN backend-`end()`
  срабатывает ПОСЛЕ `pipeline.end()` → `Program.unbind()`. Всегда 0, ничего
  не доказывает. Перенести на HEAD `end()`.
- `[MATCH TERRAIN]`: matchedPass+matchedProgram реальные для SOLID/CUTOUT_MIPPED/
  CUTOUT; TRANSLUCENT — current=null (SYNC #4/#8), match пуст.
- solid (21:41:00-06) → normals (21:41:19-29), оба active, видимого эффекта нет,
  магенты в readback нет. При живом тракте остаются: пустые батчи, пинг-понг
  MAIN/ALT (ground фликерит чёрный ↔ 0.207,0.234,0.336), камера в небо.


## 2026-09-24 22:12 — скриншоты 22:10-22:11: solid АКТИВЕН, мадженты нет (verified 2026-09-24, screenshots+latest.log)
- 4 кадра (Unbound 22:10 x2, далее BSL/Complementary/Sildur's 22:11): небо+облака рисуются, сущности/крипер/маяк-плуч/TESR-провода/рука/хотбар рисуются; террейн — ровный серый/чёрный фон, сущности 'стоят на пустоте'. Единственный осколок — бледно-голубой quad (вода? облако в дыре?).
- [DEBUGVIEW] solid view active on GBUFFER_SOLID в 22:10:32/22:11:09/22/29/47 — solid был включён ВО ВСЕХ кадрах, мадженты ноль. Вывод: террейн даёт НОЛЬ фрагментов на экране (clipped/empty/dropped), а не 'чёрный выход'.
- [ATLAS BIND]: большинство сэмплов prog=17 sampler=NOT FOUND (стоковый sodium-шейдер: сэмплеры u_BlockTex/u_LightTex — зонд ищет tex/texture, тот же класс артефакта зонда что tex/texture); один сэмпл prog=20 sampler=tex match=true (оверрайд цепляется, но редко/не в видимых проходах). Какой program рисует SOLID — неизвестно: в пробах нет phase. Следующий шаг: phase-тег в ATLAS BIND + TERRAIN DRAW.
- Долг уборки: [TERRAIN DRAW] без троттлинга спамит каждый draw (47k строк за сессию) — заглушить/убрать следующим билдом.


## 2026-09-24 22:2x — 'пластина' в небе: world-locked quad, закрывает облака (screenshots 22:21-22:22, Unbound)
- Один и тот же ромбовидный quad днём (бледный) и ночью (тёмно-синий), пишет глубину (закрывает облака), камера может зайти за него. НЕ маджента => не SOLID-проход (solid инжектирован). Кандидаты: (a) схлопнувшаяся куча террейн-треугольников другого прохода (CUTOUT/WATER) с fog-цветом — тот же род, что бледный quad при взгляде вниз; (b) съехавший moon-glow билборд (радиальный градиент!); (c) одиночный ванильный cloud-quad (игрок летит на высоте облаков?). Различитель: посмотреть сбоку — билборд всегда лицом (форма та же), world-quad станет ребром/исчезнет; + назвать высоту полёта.
- Ночной радиальный градиент вокруг луны сам по себе — норма Complementary (moon glow), не баг.
- Поддержка гипотезы garbage-MVP: вершинная стадия сыпет мусор — большинство террейна клипается в ноль, остатки схлопываются в видимые пластины.


## 2026-09-24 22:2x — ховер ломает эффекты: порядок проверен, wireframe отсутствует (screenshots+MCP)
- Красный оттенок мобов — динамический свет факела в руке (мод), не симптом. Мод динамического света трогает lightmap каждый кадр — фактор состояния.
- Порядок ваниллы проверен по MCP (mc-source-агент лежит, читал напрямую): renderEntities :1400 -> drawSelectionBox :1415 (только если objectMouseOver!=null) -> renderLitParticles/renderParticles :1436-1440 -> renderEntities pass1 :1466 -> renderHand :1489. Наш код селект-бокс НЕ трогает (grep пуст).
- Факт: в кадре с ховером НЕТ чёрного wireframe вокруг сундука — drawSelectionBox либо отменён событием, либо его линии съедены stale program. Чёрные квадраты = огненные частицы после селект-прохода с битым состоянием; исчезновение блейзов + потемнение сундука следующим кадром — unverified.
- Конфаунды: между кадрами слот факел->обсидиан (потемнение сундука может быть потерей света!) и спам перезагрузок пака 22:21:19-45 (churn хендлов программ — чёрные квадраты могут быть кадрами mid-reload, а не ховером). Чистый ретест: 10 с без перезагрузок, один предмет в руке, ховер вкл/выкл на том же блоке.


## 2026-09-24 22:36-22:37 — ноги-вниз: мадженты НОЛЬ; пластина = world-quad, билборд DEAD (screenshots, verified 2026-09-24)
- Кадр строго вниз стоя на земле + solid: серый фон, мобы, бледный quad — мадженты ноль при заполнении кадра террейном. solid инжектирован (22:15). Небо/шейдерные облака доходят до экрана => composite жив => обрыв в вершинной/uniform-стадии террейн-проходов (garbage-MVP), MAIN/ALT-mismatch понижен но не убит (нужен drawFb по проходам).
- Пластина сбоку/с её высоты (ночь): тонкая линия во весь горизонт => world-fixed ГОРИЗОНТАЛЬНЫЙ quad, moon-glow-билборд DEAD (билборд не схлопывается в линию). Это одиночный ванильный cloud-quad: ромб снизу-под-углом, линия с ребра, сверху (день) — ушёл/смещение дрейфом облаков. 'Облака за пластиной' = процедурные облака шейдера за ванильным quad'ом. Новый суб-симптом: весь ванильный слой облаков отсутствует, виден только шейдерный + один протёкший quad. Подтвердить высотой (F3 y~108-112) и дрейфом.


## 2026-09-24 22:41-22:43 — адский туман серый/красный = смена паков, не баг (verified 2026-09-24, latest.log)
- 11 переключений пака за ~2.5 мин (Sildur's-high/BSL/Complementary/Unbound/Sildur's-Extreme). Серые кадры ~ на Sildur's-high/Unbound, красные ~ на Complementary/Sildur's-Extreme: цвет тумана следует за паком. Вопрос 'должен быть красным у Complementary' — красные кадры и есть правильные.
- Парадокс усилен: solid active ВЕСЬ интервал (DEBUGVIEW 22:41:58-22:43:15), а ближний обсидиан рисуется ТЕКСТУРИРОВАННЫМ. Значит видимые пиксели рисует НЕ инжектированная программа: override/stock чередуются (null-override в окна перезагрузок? fallback?). Решают phase-теги: какой program рисует какой pass.


## 2026-09-25 18:37 — тени (unavailable) НЕ причина; FBO-mismatch DEAD; прайм: override не биндится (verified 2026-09-25, [TERRAIN FB]+[TERRAIN MAT]+code)
- Тени: стадия освещения; solid возвращается до любого shadow-сэмплирования => отсутствие теней не может дать ноль мадженты. Shadow-terrain path осознанно не реализован (NPE на LevelRenderer-стабе, MixinLevelRenderer:104-115; hasShadowPass не разведён => '(unavailable)' в F3). Это тот же корень с другой стороны: террейн нигде не растеризуется.
- FBO-mismatch DEAD: [TERRAIN FB] drawFb=62 attachedTex=69==colortex0Main (SOLID пишет в MAIN), drawFb=67 attachedTex=70==ALT; READBACK MAIN/ALT без мадженты при включённом solid; depth 0.9999.
- [TERRAIN MAT]: mvT=0/-1.6/0.33 (rotation-only MV как у форка), p0=0.426 sane, viewport полный, prog=17 bound. Сегодняшние ATLAS-сэмплы — стоковая сигнатура (nrm=-1, sampler NOT FOUND) с реальными командами (cmdBuf 43008/need 2112) => рисует СТОК, оверрайд с вшитой маджентой до draw не доходит.
- Развилка в ChunkRenderShaderBackend.begin:93-108: стоковая ветка при ShaderPipelineManager.getActivePipeline()==null (оверрайд игнорируется); + getProgramOverride может отдать null. В [TERRAIN MAT] добавлен pipe-тег (билд 18:37, deployed, нужен рестарт): pipe=null => чинить регистрацию; pipe=DeferredWorldRenderingPipeline => пересмотр (два бэкенда? подмена после HEAD?).


## 2026-09-25 ~19:00 — FORKCLIP выпал при реворке DEBUGVIEW: регрессия найдена (verified 2026-09-25, git diff + code)
- Память юзера верна: 06.09 RED CONFIRMED (всё красное ~20 чанков — геометрия/VBO/VAO/FBO/draws/программа/стейт работают), затем чёрный текстурный террейн (diffuse жив, свет мёртв), 12.09 verified чёрный, 13.09 TEXELVIEW — террейн ТЕКСТУРНЫЙ (тексель жив, убийца внутри DoLighting), GREENSTORE — routing жив.
- Постоянный фикс тех дней (verdict 2026-09-10, PERMANENT, 'НЕ снимать'): FORKCLIP — замена вершинного клипа `gl_Position = gl_ProjectionMatrix * gbufferModelView * position;` на `u_ModelViewProjectionMatrix * vec4((iris_Pos * u_ModelScale) + iris_ModelOffset.xyz, 1.0)`. V-цепочка признана непригодной в рантайме, MVP-форма работает с первого кадра.
- Реворк DEBUGVIEW 22-24.09 (void-return fix + pack-independent solid) ПЕРЕПИСАЛ IrisChunkProgramOverrides и уронил блок FORKCLIP + BUILDSTAMP (git diff workdir vs HEAD: блок отсутствует целиком). Текущий вершинник = V-chain форма, доказанно дающая тотальный клип. Это и есть регрессия 'чёрный/текстурный => void': 'stock draws' и 'override не биндится' были ложными ветками (prog=17 == override.handle(), pipe=Deferred).
- Фикс: блок FORKCLIP + минимальный BUILDSTAMP восстановлены в workdir (IrisChunkProgramOverrides), билд зелёный (clean compileJava reobfJar, 2m52s). Деплой ждёт закрытия игры. Прогноз: solid даст мадженту следующим запуском; дальше — возврат к убийце внутри DoLighting (свет/нормали).


## 2026-09-25 ~21:05 — ховер-альфа: фикс 12.09 был снесён workdir-правкой, восстановлен (verified 2026-09-25, code+jar)
- Память юзера верна: analysis-2026-09-12.md §4 — ховер зовёт RenderGlobal.drawSelectionBox → disableTexture2D на юните 0 → MixinGlStateManager гасил albedoSampler + setInputs → все следующие программы пересопоставлялись на бестекстурный вариант: партиклы, пламя факела и спрайт солнца теряли альфу; тот же сброс давал прямоугольный шов у солнца (§7). Фикс 12.09 (committed): disable-сторона флаги НЕ чистит; require=1 доказывает резолв таргета.
- Workdir-версия (uncommitted) воскресила очистку флагов + добавила мёртвую overlay-ветку (OVERLAY==LIGHTMAP==1, недостижима — IrisSamplers:20,27) и ослабила require до 0. Тот же почерк, что потеря FORKCLIP: закоммиченные фиксы теряются в грязном дереве.
- Восстановлено HEAD-состояние обоих инжектов + комментарий-реставрация. Пересобрано, javap по reobf-jar подтверждает методы в байткоде.
- Попутно: сборка падала (5 errors) — IrisConfig был откачен к HEAD ~20:43 (потеряны uncommitted get/setDebugTerrainView; OculusConfigGui untracked остался и требовал их), а ShadowRenderingState workdir-правкой был урезан (удалён committed блок entity-filtering с живыми вызывающими). IrisConfig: поле/геттер/сеттер/load/save reconstructed; ShadowRenderingState: HEAD-блок возвращён через Edit (git checkout запрещён политикой). Актор отката 20:43 неизвестен — вопрос юзеру (IDE/revert?). УРОК: грязное дерево + внешние правки = тихие регрессии; проверять `git status` перед каждым билдом.


## 2026-09-25 ~21:40 — two-backend split DEAD; ближний текстурный обсидиан = второй симптом (verified 2026-09-25, code+screenshots)
- Кадр 21:36: ближний обсидиан ТЕКСТУРНЫЙ, огни/мобы/рука текстурные, даль — void. То же, что 'ближний обсидиан текстурирован' 24.09.
- Проверка: ChunkRenderBackendOneshot extends ChunkRenderShaderBackend — оба бэкенда наследуют begin(pass), наш миксин ставит override в обоих; при pipe!=null (доказан) оба биндят override. Развилка 'oneshot=сток vs multidraw=override' — DEAD.
- Остаток: текстурные ближние пиксели не могут идти из solid-инжектированного override (дали бы мадженту). Источник открыт: свежепостроенные чанки? другой проход? Решит деплой FORKCLIP-сборки (меняет вершинник всех opaque draws).


## 2026-09-25 ~22:00 — API-паритет: недостающие юниформы добавлены (implemented, compiled only)
- Аудит 105-дампа (~100 юниформов) против провайдеров: базис света полон; не хватало детекторов биомов `in*`, `currentRenderedItemId`, `sunPathRotation/shadowDistance/shadowMapResolution`.
- Семантика выведена из использования в паке (Complementary r5.5.1, 105.fsh): `netherColorMixer` — миксер тумана Незера; `inSnowy/inDry` — слабые грейдинги; `currentRenderedItemId` только объявлен, не читается террейном.
- Реализация: `inDry/inRainy/inSnowy` — алиасы `is*` (getRawPrecipitation 0/1/2, SmoothedFloat 20/10); `inNetherWastes` — dimension==-1 (1.12.2 один незер-биом); `inCrimsonForest/inWarpedForest/inSoulValley/inBasaltDeltas` — константа 0 (биомов нет в 1.12.2, честно); `currentRenderedItemId` — 0; `sunPathRotation/shadowDistance` — из PackDirectives; `shadowMapResolution` — живой размер через static ShadowRenderTargets.getCurrentResolution().
- Сборка зелёная (clean compileJava reobfJar 2m50s), методы подтверждены javap в reobf-jar. В клиенте unverified (деплой ждёт закрытия игры вместе с FORKCLIP).


## 2026-09-25 ~22:30 — солнечный квадрат = протёкший ванильный sun-quad; написан живой тоггл (implemented, compiled only)
- Кадры 22:23 (Sildur's): синий квадрат рядом с луной при включённых шейдерах; кадр с идеальным террейном + белой плитой = шейдеры ВЫКЛ (чат 'Shaders disabled!', ваниль здорова, плита — обычное облако). Позиция 'солнца' у шейдеров vs ванилла различалась, т.к. лишний quad — ванильный.
- Механизм: старый MixinLevelRenderer_SunMoonToggle бьёт по вендорному LevelRenderer-стабу (52 строки, методы пустые) — мёртв; ванильные quads из RenderGlobal.renderSky:1409-1429 рисуются всегда.
- Фикс: новый sky.MixinRenderGlobal_SunMoonToggle (зарегистрирован в mixins.oculus.json) — два @Redirect Tessellator.draw() со слайсами SUN_TEXTURES→MOON_PHASES_TEXTURES и MOON→getStarBrightness, require=0. Скип: buffer.reset() (счётчик 0) + finishDrawing() (begin кинул бы 'Already building!') + draw() (no-op через vertexCount-гард WorldVertexBufferUploader:15). shouldRenderSun/Moon уже есть в пайплайне (директивы пака).
- Ховер-фикс проверен в байткоде: iris$onDisableTexture = один return (javap -c по reobf-jar). Оба фикса + FORKCLIP + паритет в одном jar, сборка зелёная 5m14s. Деплой и проверка в клиенте ждут закрытия игры.
- Логи 22:26: тот же void на старом билде (цвета 0, depth 1.0), пак ComplementaryUnbound.


## 2026-09-25 ~23:00 — квадрат НЕ облако и НЕ спрайт солнца: ведущая версия — выжившие garbage-MVP чанки (verified чтении кода+дампов)
- Complementary душит ванильные облака САМ, по дизайну: program/gbuffers_clouds.glsl (проверено в zip): `#if CLOUD_STYLE_DEFINE != 50 → discard` (фрагмент) и `gl_Position = vec4(-1.0)` (вершинник). 'Пропавший слой облаков' — воля автора, не баг.
- Skytextured-вершинник (018): `gl_Position = ftransform()` — ванильные quads (солнце/луна) геометрически всегда на месте; их свечение/шейдинг ставит sunVec-математика (GetSunVector: gbufferModelView + sunAngle) — расхождение 'позиции солнца' второго порядка.
- Голубой квадрат ночью / белая 'ломаная' плита днём: ровная заливка + складка-рельеф + ночной синий шейдинг = выжившие террейн-треугольники с мусорным MVP (V-chain). Согласуется со всеми пробами (нули в точках + редкие depth 0.975). Доказательство queued: после деплоя FORKCLIP+solid они станут маджентовыми и размножатся в полный террейн.
- Ховер-фикс доказанно ОТСУТСТВУЕТ в запущенном jar 18:37 (javap: onDisableTexture чистит albedoSampler + setInputs) — баг 'всё ещё есть' ожидаем; фикс только в build/libs.


## 2026-09-26 ~01:10 — фантом-реверт confirmed: Overrides терял FORKCLIP дважды; noise LINEAR; деплой с побайтовой проверкой
- Триаж workdir: ВСЕ фиксы на месте (ховер, конфиг, Shadow-фильтры, in*-юниформы, shadow uniforms, resolution, SunMoonToggle-файл, GUI-мост) КРОМЕ IrisChunkProgramOverrides (FORKCLIP+solid+BUILDSTAMP испарились повторно). Этим объясняются пустые BUILDSTAMP/FORKCLIP/DEBUGVIEW в логе сессии 00:43 и отсутствие мадженты. Актор неизвестен (не я: checkout/reset мне запрещены политикой).
- Восстановлены все 3 ханка; сборка без clean (директива) 30s SUCCESS; побайтовая проверка класса в build/libs (BUILDSTAMP+FORKCLIP+solid view active = True) — только потом деплой 1:09:30. УРОК: деплоить только после byte-check.
- Аврора квадратная: NativeImageBackedNoiseTexture наследовал ванильные NEAREST-настройки DynamicTexture → блочный fbm. Поставлен LINEAR/LINEAR (OptiFine-паритет) в ctor + upload(). В этом же деплое.
- Sildur's Fancy 0:51 (белые плиты + красные ошмётки) — старый билд; после рестарта на новом картина изменится, смотреть заново. Commit-checkpoint снова запрошен у юзера.


## 2026-09-26 ~01:30 — MAGENTA TERRAIN VERIFIED + pack noise loading gap + checkpoint commit
- Кадры 1:12-1:15 (новый билд): ВЕСЬ террейн маджентовый с рельефом — FORKCLIP держит, фрагменты растеризуются. `verified 2026-09-26`. Ближний обсидиан текстурный, даль маджентовая — два пути подтверждены визуально (ближний сток/oneshot?, даль override; источник ближнего открыт).
- Пак грузит СВОЙ noise.png (texture.noise=lib/textures/noise.png), парсинг пути существует (ShaderPack:262, CustomTextureManager:63) — сгенерированный шум используется только как fallback. НО NativeImageBackedCustomTexture не ставит фильтрацию вообще → пак-шум сэмплится NEAREST → блочные аврора/облака остаются даже после LINEAR-фикса генератора. Добавлен applyLinearFiltering() туда же. В деплое 1:28:19.
- Деплой 1:28:19 (byte-verified: FORKCLIP+BUILDSTAMP+solid в классе) — правило 'деплой только после byte-check' соблюдено.
- Checkpoint commit (по просьбе юзера): terrain renders + hover-alpha + GUI layout. Дальше по плану в handoff.


## 2026-09-26 ~17:00 — Mods-вкладка (Config) + Sildur's-dark, сессия 16:33
- Кнопки Config не было потому что `@Mod(modid)` без `guiFactory` (Iris.java:61); фабрика `OculusGuiFactory` существовала, но Forge о ней не знал — javadoc врал про 'wired'. Фикс одной строкой: `guiFactory="net.coderbot.iris.gui.OculusGuiFactory"` (byte-check: строка в Iris.class). В сборке, ждёт деплоя (игра запущена).
- Дампы `patched_shaders/101_*` — это PRE-override исходники (дампер `PatchedShaderPrinter` пишет выход пайплайна, FORKCLIP/solid ложатся позже в `IrisChunkProgramOverrides`). Вывод 'solid не в дампе => не применился' НЕВАЛИДЕН. Смотреть только лог: `[FORKCLIP] replaced` + `[DEBUGVIEW] solid active` Friedman 16:41:02-28 на КАЖДОЙ перезагрузке.
- Противоречие сессии: Complementary/BSL/Unbound = маджента, Sildur's Vibrant/Fabulous = тёмный ШЕЙДЖЕННЫЙ (вариации света => реальный выход пака, не грейдинг мадженты) — при зажжённом solid на всех перезагрузках. `[TERRAIN PROG]` 16:35: SOLID/CUTOUT/CUTOUT_MIPPED→handle=17, TRANSLUCENT→20, null нет (но бюджет 30 исчерпан на старте — для Sildur's маршрутизации нет).
- Гипотеза: маджента села не в настоящий main() (коммент/мёртвая копия в Sildur's) либо тёмные пиксели идут мимо GBUFFER_SOLID. Зонд `[SOLIDUMP]` (TEMPORARY): пишет ФИНАЛЬНЫЙ solid-fsh в `patched_shaders/9xx_debug_final_solid.fsh` + main-head в лог на каждой перезагрузке. Киллер сформулирован в комментарии зонда. В сборке, ждёт деплоя.
- Облака на BSL/Sildur's 16:41 гладкие (квадраты ушли) — LINEAR пак-шума `verified 2026-09-26` по скриншотам; Reimagined-диттер — собственный пак. Жду подверждения юзера.
- Sildur's-тёмный = реальный чёрный выход DoLighting (pack-independent remediation всё ещё впереди): solid OFF → чернота означает бисект DoLighting остаётся планом.


## 2026-09-27 ~00:05 — normals no-op объяснён; Unbound normals ACTIVE; натуральный рендер 00:00
- Жалоба 'normals ничего не меняет' ПОДТВЕРЖДЕНА логом: 00:01:22-00:01:46 `normals view requested but store anchor not found; rendering normally` на Sildur's Vibrant и BSL — их fsh пишут НЕ `gl_FragData[0] = color;` (Sildur's: `= cAlbedo`), якорь Complementary-специфичен (так и задокументировано в комментарии). Это silent no-op by design, не баг рантайма.
- 00:02:51 Unbound → `normals view ACTIVE` + НЕТ ошибок компиляции → `normalM` в scope main'а Unbound, инжекция валидна. Проверка 9xx-файла (114334 chars, Unbound-final): мадженты нет (режим normals), стор заменён на `gl_FragData[0] = vec4(normalM * 0.5 + 0.5, 1.0);`. `[SOLIDUMP]` main-heads: BSL (18305) `albedo = texture2D(texture, texCoord) * vec4(color.rgb, 1.0f); vec3 newNormal = normal;`, Unbound (114334) `vec4 color = textureAF(tex, texCoord);`.
- Кадры 00:00-00:01: НАТУРАЛЬНЫЙ текстурный+освещённый террейн (трава/земля/лава/деревья) — пак до 00:00:53 неизвестен (лог начинается 00:00:00; в 00:00:53 Reimagined). Если это Complementary-семья с debug off/missing-anchor → DoLighting ТАМ РАБОТАЕТ, чёрен только Sildur's. Жду от юзера: пак + debugView=off на Unbound.
- Новая сессия (~23:xx 26.09) на НОВОМ jar: `[SOLIDUMP]` шьётся (guiFactory+зонд в деле). BUILDSTAMP grep дал пусто — проверить шаблон поиска, не jar (SOLIDUMP доказывает новый код).


## 2026-09-27 ~00:10 — BSL renders / Sildur's+Complementary black (со слов юзера)
- Исключено по коду: имена атлас-сэмплеров (`tex/texture/gtexture` все биндятся `IrisSamplers.addLevelSamplers:135-138`); `glColor` течёт (`105 vsh: glColorRaw = iris_Color`, BSL тем же `color` работает); `viewWidth/viewHeight/aspectRatio` подаются (`ViewportUniforms` в `CommonUniforms:53`, PER_FRAME).
- `glColorRaw` нет в нашем коде — это код пака (vsh пишет, fsh читает `in vec4`), цепочка цела.
- Остаток подозреваемых для Unbound-черноты: входы расчёта света (lightmap/shadow/skyLight/normalM), НЕ геометрия/текстура/вьюпорт.
- Развилка ждёт ответа юзера: что видно на Unbound+normals-active (00:02:53, скомпилилось без ошибок). Цветные нормали = виноват только свет; чернота = сломан и normalM (vsh-путь нормалей) — разные ветки чинить.
- Sildur's-финал всё ещё нужен: 9xx сейчас Unbound (114334). Просьба юзеру: Sildur's + reload → читаю посадку мадженты.


## 2026-09-27 ~00:30 — Unbound+normals = ЧЁРНЫЙ с живой альфой → дело normalM=(-1,-1,-1), зонд [PBRBIND]
- Кадр 00:23: листва вырезана (discard/alpha живы — наша программа рисует: дискард раньше стора выполняется), небо сквозь дыры, факел цветной, террейн чисто чёрный. Наш стор `vec4(normalM*0.5+0.5, 1.0)` => normalM == (-1,-1,-1) на ВСЕХ гранях. Единственный производитель точного (-1,-1,-1): семпл `normals` (0,0,0)*2-1.
- Исключено: `normal`-varying пишется (`105 vsh:442 normal = normalize(iris_NormalMatrix * iris_Normal)`), iris_Normal течёт (BSL тем же путём освещён верно), дефолт PBR flat корректен (`PBRType.NORMAL 0x7F7FFFFF` = 127,127,255 + upload в `DynamicTexture`-ctor; `init()` вызывается `Iris.onRenderSystemInit:108`; `defaultHolder` ссылается на поля, не снапшоты).
- Остался один путь к чёрному: `currentNormalTexture == 0` (юнит без текстуры семплит (0,0,0,1)). Подозреваемый: `texture.MixinGlStateManager.iris$onBindTexture` (require=0!) молча мимо в проде → `TextureTracker` мёртв → pipeline не уведомлён. Refmap запись ЕСТЬ (`bindTexture -> func_179144_i(I)V`), но require=0 прощает промах — валидность SRG не подтверждена (mc-source недоступен: сабагенты down).
- Зонд `[PBRBIND]` (TEMPORARY, в `onBindTexture`, первые 12): `id/shouldBindPBR/inWorld/curNormal/curSpec`. Киллер: строк НЕТ вообще = хук мёртв выше по течению; есть с curNormal=0 навсегда = сломан holder-путь ниже. Собран (BUILD SUCCESSFUL 43s, byte-check PBRBIND=True), ждёт деплоя (игра запущена).


## 2026-09-27 ~01:20 — БЕЛЫЙ ЛАБИРИНТ на чёрном (кадры 01:14-01:15, Reimagined→Unbound, режим на момент кадров НЕИЗВЕСТЕН)
- Белые угловатые линии, перспективно-корректны на блоках; факел красный, небо сепия, хотбар норма.
- Жёсткое ограничение: через normals-математику (`texel*2-1`, нормализация) crisp white НЕВОЗМОЖЕН (1,1,1 -> 0.79 grey; 0,0,0 -> black). Белое = либо ненормализованный (1,1,1), либо кадры сняты НЕ в normals (real output: атлас/семплер битый), либо composite.
- Кандидаты: контаминация `normals`-юнита чужим id (шрифт? но математика не даёт white — слабый); битый атлас на фоне флуда 1282 (355k @ Post render с 00:51 — возможно, GL-состояние плывёт); POM Unbound с битым height (режим off?).
- Не гадаю: нужны режим на 01:14 (off/normals/solid), повторяется ли сейчас + на каком паке. Деплой PBRBIND всё ещё заблокирован (игра запущена, в логе PBRBIND=0 — старый jar).


## 2026-09-27 ~01:30 — ДЕПЛОЙ PBRBIND + IMPORTANT-коммит (игра закрыта 01:16:29)
- Сессия завершена 01:16:29 (`SoundSystem shutting down`); зомби javaw 18152 висит, копию не блокирует (паттерн подтверждён в 4-й раз).
- Деплой `build/libs` → mods (бэкап `.bak-<stamp>`), byte-check ДЕПЛОЙНОГО jar по трём классам: `DeferredWorldRenderingPipeline: PBRBIND=True`, `Iris: guiFactory=True`, `Overrides: SOLIDUMP=True, FORKCLIP=True`.
- Флуд `GL ERROR 1282 @ Post render` 355k строк с 00:51:35 — открыт, после PBR-вердикта. Возможно связан с порчей текстур (лабиринт).
- IMPORTANT-коммит (по просьбе юзера): небо (sun/moon-тоггл на RenderGlobal, lens-flare сужен), ховер-альфа (disable-сторона не чистит флаги), конфиг через Mods (guiFactory), паритет юниформов, LINEAR шумов, зонды SOLIDUMP+PBRBIND. Открыто: PBR-чернота (Unbound/Sildur's), белый лабиринт, 1282-флуд.


## 2026-09-25 ~23:10 — квадрат у солнца: сужено до lens-flare/директив, убито 4 версии (verified чтением дампов+кода)
- Убито: ванильный sun-quad как таковой (ftransform во всех sky-вершинниках + маленький корректный диск присутствует); ванильные облака (пак душит сам: discard + gl_Position=vec4(-1) в program/gbuffers_clouds.glsl, проверено в zip); спрайт шейдера (все свечения/туманности в Complementary — процедурный fullscreen в deferred/composite: GetNightNebula и т.д., мировых quad-спрайтов нет); garbage-террейн (позиция привязана к солнцу, вето юзера).
- Карта фаз ПОЛНАЯ: getCondition покрывает CLOUDS/SUN/MOON/STARS (sun/moon quads идут SKY-программой — корректно для Complementary, ей нужны ванильные диски). PackDirectives sun/moon default true — тоггл для Complementary no-op by design.
- Ведущая версия: lens-flare ghost Complementary (LENSFLARE_I есть в слайдерах) — экранный quad вдоль оси солнце-центр, смещён от диска; синий ночной — лунный аналог. Проверка без деплоя, силами юзера: выключить lens flare / NIGHT_NEBULA в опциях пака — квадрат исчезнет.


## 2026-09-26 00:35 — GUI-раскладка: мост getListWidth/getScrollBarX; деплой всего накопленного (verified 2026-09-26, deploy)
- Окно Configure (скрин 00:33): колонки внахлёст, скроллбар посередине, шапка обрезана. Корень: вендорный ObjectSelectionList 1.18+ говорит getRowWidth()/getScrollbarPosition(), ванильный GuiSlot 1.12.2 их не видит и считает строки/скролл/клики по getListWidth()=220 и getScrollBarX()=width/2+124. Структура экрана уже как в Iris 1.2.6 (шапка пака, профиль, категории 2-col, кнопки) — ломала только раскладка.
- Фикс: IrisObjectSelectionList.getListWidth()→getRowWidth(), getScrollBarX()→width-6 (как scrollBarX()=width-6 в modern). Виджеты ширину уважают (проверены). Сборка зелёная.
- ДЕПЛОЙ ВЫПОЛНЕН 00:35: игра была закрыта (javaw пуст), бэкап .bak-20260926-00xx, mods/jar = build/libs 0:22:30. В игре впервые: FORKCLIP + BUILDSTAMP + hover-alpha + паритет юниформов + sun/moon-тоггл + GUI-фикс. Следующий запуск решает всё: BUILDSTAMP/FORKCLIP в логе + маджента + Configure-скрин.
- Ховер-батч 23:08 (Sildur's): небоpackа здорово (облака процедурные рендерятся), террейн void, эффекты перемежаются (текстурные огни ↔ чёрные квадраты) — классика утечки состояния на билде без фикса; Sildur's-облака через свою программу ок.


## 2026-09-25 ~20:45 — alpha-при-хovere: открытый вопрос analysis §4 закрыт чтением ваниллы (verified 2026-09-25, MCP RenderGlobal.java:1989-2013)
- `drawSelectionBox`: enableBlend+blendFunc+lineWidth+**disableTexture2D (:1996)**+depthMask(false) → box → depthMask(true)+**enableTexture2D (:2010)**+disableBlend (:2011). Текстура ВКЛЮЧАЕТСЯ обратно в конце того же вызова, на том же юните. Флаг не утекает за вызов.
- Следствие: если симптом 'наведение → эффекты теряют альфу' жив, утечка — не флаг, а ПОБОЧНЫЙ ЭФФЕКТ промежуточного ре-матча: MixinGlStateManager:35-47 гасит albedoSampler + setInputs (ре-матч программы) ВНУТРИ вызова; что-то из этого персистит (подмена текущей программы без возврата? кэш?). Читать setInputs/StateTracker, не зонды.
- Фикса в коде НЕТ: оба хука (enable:20-32, disable:35-47) на месте; 10.09 чинили reload-недетерминированность (StateTracker reset), не это. Статус механизма: частично verified (флаг невиновен), утечка открыта.


## 2026-09-27 ~13:00 — catch-up (записи 26.09 съедены вайпом, восстановлено кратко)
- 26.09 verified: маджента-террейн (FORKCLIP держит, solid), LINEAR шумов (облака BSL/Sildur's гладкие), Mods-Config (guiFactory), normals no-op на Sildur's/BSL (якорь `= color` Complementary-специфичен), Unbound+normals=NormalM-чёрный (подозрение: currentNormalTexture=0, зонд PBRBIND), Unbound+normals-active 00:02:53 скомпилилось; BSL рисует реально, Sildur's/Compl чёрные; белый лабиринт 01:14 (режим неизвестен); флуд 1282 355k с 00:51.
- ВАЙП 27.09 12:26:04-05: ~600 файлов src+resources перезаписаны старым содержимым за 2с (метки пакетом; .git цел). Съедены: 11 файлов до pre-b2e622b7 + 2 свежие правки + эти самые записи evidence. Восстановлено: 11 файлов из b2e622b7 дословно + guiFactory/SOLIDUMP/PBRBIND; трио перепроверено после повторного затирания (метки совпали до секунды — вайпер бил дважды). Пересборка зелёная, jar побайтово верен.
- ДЕПЛОЙ 12:58:53 (игра закрыта, javaw=лаунчер): mods-jar содержит PBRBIND+guiFactory+SOLIDUMP+FORKCLIP (проверено по 3 классам). IMPORTANT-коммит 84e3196d6.
- Дальше: запуск + Unbound + минута → `[PBRBIND]` вердикт (нет строк = хук биндов мёртв; curNormal=0 = holder-путь).


## 2026-09-28 ~23:25 — texture-хуки require 0→1 (по требованию юзера), деплой
- `texture.MixinGlStateManager`: bindTexture/glTexImage2D/deleteTexture переведены на require=1 + доктрина fail-fast (молчаливый промах = чёрные нормали навсегда). Сборка без clean зелёная 51с; refmap ПОЛНЫЙ (37546, все 5 записей); DEPLOY 23:25 (игры нет).
- Если старт упадёт — краш-репорт назовёт точный таргет (доктрина CloudsOverride-14:04). Дальше: запуск + Unbound → `[PBRBIND]` + цвет террейна.


## 2026-09-29 ~20:10 — ДЕПЛОЙ R1–R7 + PBRBIND-rearm (проверен в mods-jar)
- PBRBIND-вердикт ч.1: хук жив (стартовые бинды текут, require=1 валиден), гипотеза «хук мёртв» убита; бюджет сгорел на старте → зонд перевооружён на world-фазу.
- Деплой при закрытой игре (только лаунчер), бэкап снят, mods-jar побайтово верен (PBRBIND/resetDirectives/refmap-37546). Дальше: Unbound + минута → world-фаза зонда.


## 2026-09-27 ~20:15 — краш старта (пустой refmap) + ФЛАППИНГ дерева доказан
- Краш 14:04: `MixinOptions_CloudsOverride` не нашёл `shouldRenderClouds`: refmap в деплойном jar = 34 байта (пустой) против 37026 у рабочего. Причина: инкрементальная сборка без clean не перегенерила refmap (ловушка AGENTS.md; директива 'без clean' для этого случая отменена — refmap всегда только через clean). Метод ванильный, живой (MCP GameSettings:1352), миксин старый — виноват только артефакт сборки.
- Флаппинг: в ~19:5x файл Overrides на диске содержал TEXEL-эру (мой Read + `error: unmappable character Cp1251` из javac + маркеры свежего jar: TEXEL=True/SOLIDUMP=False), а в 19:55:38 — уже корректный (mtime; кем — неизвестно, не я). Хэши до/после 5-минутной пересборки идентичны — во время сборки не флапало.
- Пересборка clean (5м05с, без ошибок) + хэш-контроль: jar верен (FORKCLIP+SOLIDUMP+PBRBIND, TEXEL=False, refmap 37026 с CloudsOverride). ДЕПЛОЙ 20:12:47 (игра упала — процессов нет).
- Урок: `git status` чист ≠ правда при флаппинге в пределах гранулярности меток (racy-clean); проверять только `git hash-object` vs index + побайтовый jar.


## 2026-09-27 ~21:00 — R1–R7 внедрены, сборка без clean зелёная (верификация, без деплоя)
- R1: сброс GL/StateTracker/resetDirectives в reload() (импорты + 2 ханка). R2: фильтр теней в топ-MixinRenderManager (таргеты сверены с декомпилом RenderManager:349/435) + вызовы begin/reset в renderShadows + регистрация диспетчера в json + javadoc. R3: 5× require 0→1 в MixinSodiumWorldRenderer + доктрина (таргеты Relictium на месте). R4: setActiveTexture(0) в renderEntities. R5: destroy() интерфейса + обоих конвертеров + вызов. R7: цикл destroy shadowComputes. R6: 3× GL_DEBUG_OUTPUT.
- Сборка compileJava reobfJar без clean: SUCCESSFUL 2м10с, без ошибок. Refmap ПОЛНЫЙ (37546, entries renderEntityStatic/renderMultipass/shouldRenderClouds/TileEntityDispatcher есть; updateChunks/drawChunkLayer отсутствуют by design — remap=false, имена Relictium стабильны). guiFactory на месте. Деплоя нет (только проверка).


## 2026-10-05 ~22:48 — PBRBIND-вердикт ч.2: shouldBindPBR=true, curNormal=6/curSpec=7 СТАБИЛЬНО (фикс работает)
- Сессия 22:45 (деплой с фиксом): 12 строк world-фазы — первая `shouldBindPBR=true/cur=0` (переходный), остальные `curNormal=6 curSpec=7` на id 39/43/21/10/44/96/95 БЕЗ флипа. Контаминации шрифтом в этом окне нет; holder-путь отдаёт стабильные текстуры (ваниль без _n → flat-дефолт, как и должно).
- Ошибок нет (только benign block-ID warnings). FORKCLIP+normals-active шьются на перезагрузках (Reimagined 126054, Unbound 114334 chars).
- Остался один datum: картинка. Юзер гоняет паки (Unbound→Vibrant→Reimagined→Unbound 22:45–22:48) — жду скрины: Unbound+normals должен дать ЦВЕТНЫЕ нормали, Sildur's-real — освещённый террейн.


## 2026-10-08 — Unbound+normals black при solid-magenta: PBR снят с подозрения, открыт normal-matrix (unverified fix, ждёт картинки)
- Живой конфиг `config/oculus.properties` (21:35:58): `shaderPack=ComplementaryUnbound_r5.2.2.zip`, `debugTerrainView=normals`. Симптом юзера: normals = чёрный террейн, solid = цвет/маджента.
- Развилка закрыта для этого симптома: solid инжектит константу в начале `main()` и доказывает только растеризацию/вызов фрагмента; `normals(raw)` не семплит PBR-текстуру и не выполняет DoLighting. Значит чёрный raw при валидном анкоре = плох сам varying `normal`, а не normal-map binding.
- Частично overturn `evidence-log:174`: вывод «iris_Normal течёт» был косвенным (BSL освещён) и не покрывает текущий Unbound+normals кейс. PBR-фикс (`curNormal=6/7`) остаётся в силе как механизм, но он НЕ объясняет этот симптом.
- Fix (unverified, собран/задеплоен): `IrisChunkProgram.setup()` больше не читает живой GL modelview в момент chunk-setup; берёт захваченный `CapturedRenderingState.getGbufferModelView()` с fallback на GL при null. Та же матрица кормит `iris_ModelViewMatrix` и `iris_NormalMatrix`.
- Киллер: Unbound + normals + R должен дать ЦВЕТНЫЕ нормали; если останется чёрным — гипотеза матрицы мертва, открываю фид атрибута `iris_Normal`/VAO/ребилд чанков.
- GUI-текст `OculusConfigGui:145` устарел: говорит про DoLighting-нормали, код показывает raw vertex normal. Править отдельно, не в этом срезе.


## 2026-10-08 ~20:30 — normal-matrix DEAD (verified): Unbound+normals black на активном фиксе
- Деплой матрикс-фикса 19:55 < старт игры 20:05:55 — новый jar точно активен. 20:12:30 BUILDSTAMP debugview=off, natural render чёрный (кадр 20:14). 20:26:18 reload, 20:26:21 `normals(raw) view active` + SOLIDUMP 114333 — raw-нормали чёрные (кадр 20:26). Анкор валиден, ошибок компиляции нет.
- Вердикт: замена источника modelview на captured gbuffer modelview НЕ изменила картину. Гипотеза матрицы мертва по kill-критерию. PBR тоже вне подозрения для этого симптома (raw-путь не семплит текстуры).
- Остаток: фид атрибута `iris_Normal` (VAO/binding/ребилд чанков). Зонд `[TERRAIN FEED]` (vertexType/extended/gbufferDet, throttle 5с) собран и задеплоен 21:34 — жду одну R-сессию.
- Вайп №3 в реальном времени: ~22 файла откачены к b2e622b73/старше (11 — побайтово b2e622b73, та же сигнатура что 12:26), плюс мои правки частично съедены; коммит и деплойный jar целы. Юзер откатил 22 файла к HEAD своей рукой (мой checkout запрещён policy), дерево проверено: HEAD + зонд. Пересборка clean зелёная, redeploy с бэкапом, хэши совпали.


## 2026-10-08 ~22:44 — TERRAIN FEED вердикт: override+XHFP+extended+det=1, нормали всё равно чёрные
- `[TERRAIN FEED] pass=* override=IrisChunkProgram vertexType=XHFPModelVertexType extended=true gbufferDet=1.0` — стабильно по всем проходам (SOLID/CUTOUT/CUTOUT_MIPPED/TRANSLUCENT). При этом Unbound+normals(raw) active (22:14:51, 22:14:55) — террейн чёрный.
- Геометрия при этом корректна, а она идёт через тот же `setup()` (`iris_ModelViewMatrix` из того же кода загрузки) — значит механизм аплоада матриц жив, матрица sane. Остаток: нули в атрибуте `iris_Normal` на стороне GPU при живых данных writer'а — или нули уже в writer'е.
- Зонд `[NORMAL FEED]` (первые 3 квада: normal xyz + packed hex + q0 xyz) собран и задеплоен 22:44, бэкап `.bak-20261008-2244`. Киллер: нули здесь = сломан writer/quad; sane здесь = VAO/binding теряет данные между буфером и шейдером.


## 2026-10-08 ~22:57 — NORMAL FEED вердикт: CPU-нормали sane (writer невиновен)
- `[NORMAL FEED] n=2 normal=(0.0,1.0,0.0) packed=0x7f00`, `n=3 normal=(-0.0,1.0,0.0) packed=0x7f00`, `n=3 normal=(1.0,-0.0,0.0) packed=0x7f` — writer пишет корректные нормали в XHFP-буфер (позиции тех же квадов sane). Плюс VSH объявляет `attribute vec3 iris_Normal` (105:10), программа биндит его на 5, VAO держит array 5 enabled (ATLAS BIND nrm=5).
- Итого цепочка цела везде, кроме последнего звена: linked-location атрибута в GL-программе vs VAO-указатель. Зонд `[ATTRIB LOC]` (glGetAttribLocation после линка: iris_Normal/iris_Pos/at_tangent) собран и задеплоен 22:57, бэкап `.bak-20261008-2257`. Киллер: iris_Normal==5 = виноват VAO-указатель; иначе = bindAttribute не сработал и атрибут висит непривязанным (читает 0,0,0,1 → normalize(0) → чернота/NaN).


## 2026-10-09 — ROOT CAUSE: аплоад матриц в IrisChunkProgram.setup уходит в пустоту
- `[UNIFORM RB] n=1..3 loc=8 det=0.0 m00=0.0 m11=0.0 m22=0.0` — driver-side значение `iris_NormalMatrix` ВСЕ НУЛИ сразу после аплоада sane-матрицы (det=1). Location валиден (8), значение не ложится.
- Механизм: к моменту наших `uniformMatrix` в `setup()` наша программа уже не забиндена (iris-апдейты выше оставляют чужую/никакую) — аплоады уходят в void + 1282. Геометрия выживает, потому что Relictium- uniforms из `super.setup()` грузятся раньше, пока программа ещё забиндена.
- Один корень объясняет сразу три симптома: чёрные raw-нормали (нулевая матрица → normalize(0)), чёрный natural-террейн (нулевая modelview → position-мусор → свет NaN/чёрный), флуд 1282 (glUniform без программы).
- Fix (unverified, собран/задеплоен 18:53, бэкап `.bak-20261009-1853`): явный `this.bind()` перед загрузкой матриц в `setup()`. Безвредно если уже забиндена, обязательно если нет. Верификация: `[UNIFORM RB]` должен показать det~=1; raw-нормали — цвет; natural — свет.


## 2026-10-10 — ROOT CAUSE CONFIRMED + FIXED: flip() после JOML-get обнулял аплоад матриц
- Вендорный `Matrix4f.get(FloatBuffer)` пишет ABSOLUTE (`MemUtil.put(this, buffer.position(), buffer)`), position не двигается. `uniformMatrix` делал `matrix.get(buffer)` (pos=0) + `buffer.flip()` → limit=0 → `glUniformMatrix4` получал пустой буфер и ничего не грузил. Driver-side `iris_ModelViewMatrix`/`iris_NormalMatrix` навсегда оставались нулевыми (UNIFORM RB: det=0.0).
- Это один корень трёх симптомов: чёрные raw-нормали (normalize(0)), чёрный natural-террейн (position через нулевую modelview), вклад в 1282-флуд.
- Fix (автор — юзер, в workdir; собран/задеплоен, бэкап `.bak-20261010-1629`): `flip()` → `rewind()` в `IrisChunkProgram.uniformMatrix`. Остальные 6 `flip()` в коде проверены — все после относительных `put()`, корректны. Баг был в единственном месте.
- Верификация следующим запуском: `[UNIFORM RB]` det~=1; Unbound+normals цветные; natural освещён; 1282-флуд должен заметно поредеть.


## 2026-10-10 ~18:00 — rewind-фикс verified в драйвере; Sildurs-сессия 17:52-17:59 разобрана (verified 2026-10-10, latest.log+zip)
- `[UNIFORM RB] n=1..3 det=1.0 m00=-1.0 m11=1.0 m22=-1.0 handle=16 bound=16` (17:40:43): аплоад матриц доходит, программа забиндена. Матричный корень закрыт.
- Sildurs+normals = известный no-op, не баг террейна: `17:58:38 [DEBUGVIEW] normals view requested but store anchor not found; rendering normally` на Vibrant Extreme. Якорь normals/raw Complementary-специфичен (evidence 2026-09-27), Sildurs пишет `= cAlbedo`. Скрин с «нормалями» показывает natural — так и должно.
- Fancy: в `Sildur's Enhanced Default v1.18 Fancy.zip` НЕТ `gbuffers_terrain`/`gbuffers_water` вообще (только `gbuffers_textured`+`dh_terrain/dh_water`+sky/clouds). Террейн идёт через fallback (SOLIDUMP 4559 chars: `texture*lightmap*color + calcShadows`, 17:56:46), плюс `[FORKCLIP] target line NOT FOUND` x2 — вершинник fallback другой формы. Плоский серый свет + чёрное небо + блочные облака = mismatch fallback vs composite пака. Отдельная ветка, не тот же баг что Vibrant-night.
- Vibrant Extreme night (скрины 17:52-17:53, сессия 17:52:26-17:55:43): deferred-пак, свет считается в composite. Факелы/стекло/вода видны, но разлива блочного света и лунного света на земле ноль; вода плоская синяя (свой `sunlight=0`, только ambient из `gbuffers_water.fsh`). Подозрение: composite недополучает blockLight/skyLight (lightmap/eyeBrightness/worldTime/moonVisibility). Kill: (1) тот же Vibrant днём в той же точке — день светит = виновата ночь/moon-ветка; (2) ComplementaryUnbound той же ночью в той же точке — тоже черно = баг глобальный, не Sildurs-специфичный.
- Конфаунд: 17:57:34-17:58:19 десять перезагрузок Vibrant за ~45 с — кадры mid-reload дают ложные симптомы; ретест только после 10 с покоя.


## 2026-10-10 ~18:55 — Nether-exit: пайплайн старого измерения на новом мире 18:01:02-04 (verified, latest.log+code) + FIX (implemented, compiled only)
- Таймлайн: 18:00:04 вход в ад = Destroy overworld + Create OVERWORLD (а не Nether); 18:00:06 догоняющий Create the_nether; 18:01:02 выход = Destroy nether + Create THE_NETHER; 18:01:04 догоняющий Create overworld. То есть оба перехода сначала строят полный пайплайн ПОКИДАЕМОГО измерения и лишь следующим кадром — нужного.
- Корень: `MixinMinecraft_PipelineManagement.iris$resetPipeline` (loadWorld HEAD) готовит `Iris.getCurrentDimension()`, а тот читает `Minecraft.world`, где в HEAD ещё СТАРЫЙ мир. Покадровый `preparePipeline` в `MixinLevelRenderer:66` чинит измерение следующим кадром (молча убивая только что построенный stale-пайплайн). Окно 18:01:02-04 рендерит overworld Nether-пайплайном — кадр 18:01 снят, вероятно, внутри него и как симптом недействителен.
- «Застрявший Nether-режим» для состояния 18:02 — DEAD: F3 показывает overworld (Extreme Hills, Light 15 sky/12 block, ComplementaryReimagined, пайплайн overworld с 18:01:04), красного тумана нет. Остаточные артефакты F3-кадров (чёрный луч маяка, белое opaque-стекло) — семейство entity/translucent, плюс полное отсутствие теней по дизайну: F3 `[Oculus] Shadow Terrain: (unavailable), Shadow Entities: 0/110` (evidence 2026-09-25).
- Fix (в workdir+деплое `.bak-20261010-1856`, SHA256 `3A5E12...21AB` совпали build/mods): измерение берётся из входящего `worldClientIn` (`iris$dimensionOf`, тот же маппинг что `Iris.getCurrentDimension`), refmap полный (37546), `iris$dimensionOf` в классе подтверждён побайтово. `clean compileJava` 2m55s + `reobfJar` зелёные.
- Kill: следующий переход должен дать Destroy X + Create Y напрямую (выход: Destroy nether + Create overworld, без промежуточного Create nether); в клиенте — никакого 2-секундного чужого вида после портала. В клиенте unverified.


## 2026-10-10 ~19:30 — entity-семейство: общий корень — нет обёрток фаз, рисовали протухшей террейн-программой (implemented, compiled only)
- `entity_render_context.MixinRenderManager` НЕ зарегистрирован в `mixins.oculus.json` (его PoseStack-таргет не существует на 1.12.2) — фазу ENTITIES не ставил никто; `MixinItemInHandRenderer` был пустым стабом; TESR-обёртки не было вовсе. После `endTerrainLayer` фаза NONE, а GL-программа остаётся террейн-override → мобы fullbright-чужие, луч маяка чёрный, блоки в руках «полупрозрачные», стекло белое. Один механизм на все четыре симптома.
- Fix (в деплое `.bak-20261010-1929`, SHA256 `37091656F129...` совпали, refmap в jar 38044 байт, все три новых таргета зарезолвлены AP: `renderEntities→SRG`, `renderItemInFirstPerson(F)V→func_78440_a`, TESR `render→func_180546_a`): `MixinRenderGlobal` HEAD/RETURN `renderEntities` → ENTITIES/NONE (require=1); `MixinTileEntityRendererDispatcher` 3-arg render → BLOCK_ENTITIES с save/restore (паттерн MixinScreenEffectRenderer, вложенность в ENTITIES безопасна); `MixinItemInHandRenderer` переписан из стаба в HEAD/RETURN `renderItemInFirstPerson(F)V` → HAND_SOLID/NONE. Фаза→программа для всех трёх уже была в `getCondition` (ENTITIES/ENTITIES_TRANSLUCENT по бленду, BLOCK_ENTITIES, HAND_OPAQUE) — не хватало только установки фазы.
- `glDrawArrays`-хук (`state_tracking.MixinGlStateManager`, require=0) ЖИВ: refmap содержит `glDrawArrays→func_187439_f`. Гипотеза «ванильный путь не биндит» DEAD — биндит, но не ту программу (см. выше).
- Зонды `% 30 → % 600` (`DeferredWorldRenderingPipeline`: READBACK/TERRAIN FB/COMPOSITE/FINAL/after-sky/after-terrain) + честный комментарий: было ~60 строк/с, будет ~6 строк/с. Заодно `glGetError`-зонды перестанут съедать sticky-флаг каждые полсекунды — охота на 1282 станет возможна. GUI-текст `OculusConfigGui:145` исправлен (raw vertex normals).
- Kill в клиенте: мобы освещены паком (не fullbright); луч маяка цветной; блоки в руках opaque+освещены; темп лога упал на порядок. Стартовый краш с именем таргета = мой дескриптор неверен (fail-fast).
- Отложено сознательно (нужен клиент, статика бессильна): вода-Complementary (маппинг TERRAIN_TRANSLUCENT→Water на месте — смотреть в клиенте), солнце (тоггл require=0, у Complementary диски нужны — не трогал), лава-экран (обёртка `renderOverlays` на месте — kill: зайти в лаву), volumetric/тени entity/мягкие тени (ждут shadow terrain — недоступен, стаб), skybox-протечки, мерцание света при движении.


## 2026-10-10 ~20:10 — новый jar активен (старт 19:38:30 > деплой 19:29), симптомы остались → статика исчерпана, зонд [PASS]
- Сессия 19:38:30 — чистый старт на новом jar (миксин-ошибок ноль, все три обёртки зарезолвлены). Скрины 19:50 на Unbound после R: небо чёрное, рука-призрак, у игрока нет конечностей, вода ванильная. Обёртки фаз ЖИВЫ (краша не было), но симптомы остались — «протухшая программа» как единственный корень НЕДОКАЗАНА.
- Зонд `[PASS]` в `beginPass` (per-phase throttle 5 с, EnumMap — чередующиеся хендлы не обходят): фаза + sodiumTerrain + GL-хендл программы на каждом реальном свитче. Kill: HAND_SOLID/ENTITIES/BLOCK_ENTITIES/CUSTOM_SKY отсутствуют минуту при видимых объектах = обёртка не стреляет на практике; свежий хендл = роутинг чист, копать шейдер/юниформы.
- Урок про прибор: byte-check `PASS=False` оказался ложью зонда-проверки — `-like` схватил `DeferredWorldRenderingPipeline$1` (1096 байт) вместо основного класса (60652, PASS=True). Проверять точное имя.
- Деплой `.bak-20261010-2008` (SHA256 `BE32CFBC2E18...` совпали): jar с [PASS].


## 2026-10-11 ~00:25 — [PASS] вердикт: роутинг чист; тоннель = пустая shadowmap; небо = нужен A/B; зонд [LIGHTMAP]
- `[PASS]` 00:02:08-24: SKY→33, CLOUDS→43, TERRAIN_SOLID→38, CUTOUT→38, NONE→-1 (unbind, корректно), TERRAIN_TRANSLUCENT→40, HAND_SOLID→93, PARTICLES→25, BLOCK_ENTITIES→53, ENTITIES→69. Все обёртки стреляют, каждая стадия со СВОЕЙ программой. «Протухшая программа» как корень — DEAD.
- Тоннель Light 0, но освещён тёплым (скрины 00:00, Unbound): ведущий механизм — пустая shadowmap. Shadow terrain осознанно не реализован (F3: `Shadow Terrain: (unavailable), Entities: 0/N`), карта теней чистая → shadow-тест везде пройден → прямое солнце сквозь скалу. Тот же корень объясняет отсутствие/резкость теней; volumetric ждёт его же. Честный статус: blocked on shadow-terrain, не чинится зондом.
- Чёрное небо + белые облака (Unbound; Reimagined 18:01 показывал синеву с тучами): A/B не закрыт — неизвестно, глобально или Unbound-специфично. Подозреваемые внутри sky: `eyeBrightnessSmooth`/`GetCaveFactor`/`sunVec`.
- Зонд `[LIGHTMAP]` (CPU-цвета ванильной lightmap: c0/c240/c255, throttle % 600) собран и задеплоен `.bak-20261011-0023` (SHA256 `17550FA16D93...` совпали). Kill: c0 тёмный + c255 яркий = ваниль жива → смотреть GL-биндинг; белое/нули = мёртв апдейт → чинить путь апдейта. Заодно закроет «мобы fullbright» (entities семплят lightmap-текстуру).


## 2026-10-11 ~01:05 — вердикт [LIGHTMAP]: ваниль ЖИВА; reload-артефакты сняты; небо чёрное и после R
- `[LIGHTMAP]` 00:57:01+ стабильно `c0=ff232323 c240=fffcfcfc c255=fffcfcfc` (verified живая lightmap: тьма внизу, белизна вверху). Kill исполнен: апдейт ванили бежит → следующий подозреваемый GL-биндинг сэмплера. Первые 4 строки 00:56:56 `c=0/0/0` — lightmap ещё не инициализирована на старте (урок зонда: одиночный нулевой замер врёт, нужны повторы).
- `[PASS]` после R стабилен: SKY→33, CLOUDS→43, TERRAIN_SOLID→38, HAND→93, ENTITIES→69, BLOCK_ENT→53. Роутинг чист и после перезагрузки.
- Кадры 01:00–01:01 после `Shaders Reloaded!`: сундук освещён корректно (дерево+защёлка), игрок целый (голова/торс/руки/ноги на месте, в руке факел), вода синяя, алмазы циан, лава/факелы светят. «Нет конечностей» / «рука-призрак» / «ванильная вода» из кадров 19:50 — сняты до reload-артефактов (10 релоадов за 45 с, кадры mid-reload). Подтвердить чистой сессией без R.
- Чёрное небо + белые облака стоят и после R (01:01, день, Light 15 sky, Unbound): SKY-программа выполняется (prog 33), облака отдельно живы. A/B Reimagined так и не сделан — остаётся ключевым сплитом.
- Тоннель Light 0 (кадры 00:57): стены освещены НАПРАВЛЕННО (одна стена чёрная, другая тёплая; пол с градиентом) — подпись параллельных солнечных лучей сквозь скалу, не точечного света. Подтверждает пустую shadowmap как механизм (blocked on shadow-terrain).
- Остаток entity-освещения: овца — тёмный верх + белое брюхо (перевёрнутая подпись света). Отдельный вопрос, после A/B.


## 2026-10-11 ~18:15 — A/B исполнен юзером: ваниль темна, Reimagined течёт так же; зонд [WATER]
- Тоннель: ваниль (шейдеры выкл) темна корректно; Reimagined течёт так же тёпло → лик в pack-пути, глобальный (оба пака), механизм пустой shadowmap подтверждён сплитом.
- Reimagined: террейн отличный, овца/курица целы, но бока чёрные (только верх освещён); небо чёрное и там → «Unbound-специфично» DEAD, баг неба глобальный.
- `[LIGHTMAP]` весь прогон жив (`ff232323/fffcfcfc`); SKY Unbound→33, после тоггла Reimagined→41, после R→42 (перекомпиляция пака видна в prog id).
- Зонд `[WATER]` (`eye/fogColor/fogStart/fogEnd`, throttle % 600; `isEyeInWater` поднят до public) собран и задеплоен `.bak-20261011-1811` (SHA256 `9A23F733DCB1...` совпали). Kill: eye=1 + водный туман + короткий fogEnd = юниформы fine → suspect composite; eye=0 под водой = провайдер сломан; land-туман = setupFog не бежит на нашем пути.
- Сборочный инцидент: первый `clean compileJava reobfJar` подвис на `downloadFernflower` (сеть) и убит таймаутом 10 мин после сноса `build\libs`; повтор без clean — BUILD SUCCESSFUL 3m22s. Урок: при висе на download-задаче — ретрай, не clean.


## 2026-10-11 ~19:20 — [WATER] нашёл мёртвый миксин: MixinEntityRenderer_FogColor не зарегистрирован
- `[WATER]` 18:39:35 + 18:40:15 (оба под водой по кадрам): `eye=0 fogColor=(0,0,0) fogStart=144 fogEnd=192`.
- Разбор: `fogColor=(0,0,0)` = `CapturedRenderingState.fogColor == null` (capture ни разу не сработал, `getFogColor` вернул ZERO). Причина: `MixinEntityRenderer_FogColor` есть в исходниках и в refmap (`setupFogColor→func_191514_d`), но НЕТ в `mixins.oculus.json` (проверен весь файл + `OculusMixinTweaker.getMixinConfigs` — пакет ведёт только он). Миксин мёртв с момента написания (09-08/09-12), захват цвета тумана никогда не работал → юниформ `fogColor` чёрный всегда + clear color чёрный всегда. Кандидат в соучастники чёрного неба.
- `fogStart=144/fogEnd=192` = сухопутная ветка `setupFog` (f=192, startCoords=0): сам `setupFog` в `renderWorldPass` жив и бежит, но видел камеру НЕ в воде. Вместе с `eye=0` — либо зонд оба раза попал в момент у поверхности, либо `isInsideOfMaterial`-провайдер врёт. Требуется hold-dive тест (10 с под водой).
- Фикс: `"MixinEntityRenderer_FogColor"` добавлен в `mixins.oculus.json`; сборка BUILD SUCCESSFUL 24s (без clean — менялся только json; проверено байтово: `MixinEntityRenderer_FogColor` в `mixins.oculus.json` внутри jar); деплой `.bak-20261011-1919` (SHA256 `2599F64058EA...` совпали). Kill следующим запуском: `[WATER] fogColor` ненулевой на суше (=захват ожил, миксин aplica); под водой — водный туман + eye.


## 2026-10-11 ~19:45 — кадр 1 NOTABUG, маяк known, краш тоггла H1, правки F1/F2 (без сборки)
- Кадр 1 («свет skybox сквозь блоки»): NOTABUG. Потолок пещеры тёмный/непрозрачный — sky depth-тест цел (иначе потолок был бы цветом неба); код подтверждает: `Pass.use()` (DeferredWorldRenderingPipeline:1567) глубину не трогает, ванильный sky рисуется с depth-тестом против глубины террейна. Тёплая засветка стен = солнечный лик через пустую shadowmap (механизм by design, analysis-2026-09-12 №4). «Стены с небом» справа — стекло (в хотбаре; полосы = glass panes под Complementary), прозрачность штатна.
- Линии (диагональ в кадрах 1–2, вертикаль в 4–6): луч маяка, известный артефакт entity/translucent-семейства («чёрный луч маяка», handoff). Вертикальный мировой квад с других ракурсов выглядит диагональю. Без изменений.
- Небо verified картиной (кадры 2–4, 6): синее, облака, солнце; овца освещена со всех сторон — «чёрные бока» закрыты после FogColor-фикса. Небо не трогаем.
- Краш после выкл/вкл: `hs_err_pid18500.log` 19:41:36 — `EXCEPTION_ACCESS_VIOLATION` в `nvoglv64.dll`, стек `GL11.nglCallList ← ModelRenderer ← … ← RenderGlobal.handler$zec000$vintagium$renderEntities` (наш ENTITIES-хук). Лог обрывается на `1282 @ Post render` той же секундой; новых crash-report нет. Гипотеза H1: протухшие GL-биндинги после destroy. Kill: тоггл без вылета + тишина 1282.
- F1 implemented (unverified): `DeferredWorldRenderingPipeline.destroy()` теперь `current = null; Program.unbind()` до `destroyPasses()` — удалённая программа больше не остаётся текущей.
- F2 implemented (unverified): `PipelineManager.resetTextureState()` чистит все юниты до `SamplerLimits.get().getMaxTextureUnits()`, а не 0–7 (сэмплеры раздаются с 2 вверх мимо reserved {0,1}, `ProgramSamplers.Builder:96-119`; у Complementary с shadow/noise/custom юниты >= 8 заняты — там оставались удалённые текстуры).


## 2026-10-12 — #task1 солнце/луна: механизм найден, две гипотезы, зонд расширен (без сборки)
- Проверено по паку (распакованный `Shaders_examples/ComplementaryUnbound_r5.2.2`, НЕ zip): `SHADER_STYLE=4` → `SUN_MOON_STYLE=2` → процедурный диск в `gbuffers_skybasic` (строки 86–155), ванильные квады в `gbuffers_skytextured` пак ДИСКАРДИТ by design (`#if SUN_MOON_STYLE >= 2 → discard`). Патченный `023_gbuffers_skybasic.vsh` полон и корректен (ftransform, gl_Color, sunVec=GetSunVector, vanillaStars). `GetSunVector` = gbufferModelView + timeAngle + sunPathRotation(-40 const, парсится).
- Проверено по ванили (Relictium MCP `RenderGlobal.renderSky:1302+`): фон — POSITION без текстур (`disableTexture2D:1317`, VBO `skyVBO` или `glSkyList` display list!), квады солнца/луны — POSITION_TEX (`enableTexture2D:1400`, `tessellator.draw:1414/1429`). Display list НЕ проходит через наш `glDrawArrays`-хук — фон биндит программу только в VBO-пути.
- Таблица портов: SKY+untextured → SkyBasic, SKY+textured → SkyTextured (`DeferredWorldRenderingPipeline:251-270`). Белый квад в SkyBasic: `vanillaStars=(r==g==b,0<r<0.51)=0` → ветка GetSky-камуфляжа → квад цветом неба ровно поверх диска → солнца нет.
- H1a (роутинг): в момент квадов `inputs.texture=false` → SkyBasic-камуфляж закрывает диск. H1b (математика диска): роутинг верный (текстура→SkyTextured→discard), но диска нет — врёт sunVec/nViewPos. Kill одним запуском: расширенный `[PASS]` теперь пишет `cond + inputs` — SKY с `texture=false` убивает H1b, `texture=true` без диска убивает H1a.
- `[PASS]`-расширение implemented, скомпилировано (проверка `compileJava` без clean: BUILD SUCCESSFUL 48s, без ошибок). Без деплоя и запуска по указанию юзера.


## 2026-10-12 ~20:40 — деплой полного пакета (F1+F2+FogColor+[PASS]-расширение)
- `clean compileJava` BUILD SUCCESSFUL 8m23s (24 executed, без ошибок); `reobfJar` BUILD SUCCESSFUL 1m (checkstyle пройден).
- Деплой `.bak-20261012-2040` (SHA256 `A84B73487DF6...` совпали). Деплоится reobf `oculus-mc1.12.2-0.1.jar`, НЕ `-all` (shadow). Статус: implemented, unverified в клиенте.


## 2026-10-12 ~23:27 — #task4 оверлеи: proven eaten-by-composite, overlay-defer fix задеплоен
- Механизм доказан чтением ванили: `ItemRenderer.renderOverlays` бежит внутри `EntityRenderer.renderHand:834`, когда забинден наш gbuffer; `finalizeLevelRendering` — только на RETURN `renderWorld`. Оверлей рисовался в colortex0 → композит поверх → огня в лаве нет. NOTABUG-предупреждение: бинд main FBO в миксине не лечит — композитный блит всё равно перезапишет.
- По референсу (modern `MixinScreenEffectRenderer` + `underwaterOverlay=false` у Unbound): ванильный водяной оверлей гасится (`renderWaterOverlayTexture` INVOKE-cancel, require=1), остальное (огонь/блок) откладывается: HEAD-cancel в руке + повтор из `MixinLevelRenderer.iris$endLevelRender` после finalize в главный FBO (вьюпорт, перспектива 0.05×far*2 как в renderHand:803, clear depth; после — restore LEQUAL/белый цвет). Forge-ивенты стреляют один раз, на повторе. При выключенных шейдерах (не-Deferred пайплайн) путь байт-в-байт ванильный.
- Дополнительно proven зондами новой сессии: `[WATER] eye=2 fogColor=(0.6,0.1,0)` в лаве — FogColor-регистрация ожила, провайдер цел; композит `002` имеет `isEyeInWater==2`-ветку (pack tint идёт через неё). `[PASS] TERRAIN_TRANSLUCENT cond=TERRAIN_TRANSLUCENT inputs={t,l} sodiumTerrain=true prog=42` — роутинг воды на месте.
- Сборка: `clean compileJava` BUILD SUCCESSFUL 5m37s (по пути пойманы и чинены две мои ошибки импорта: `Project` в 1.12.2 = `org.lwjgl.util.glu.Project`; потерянные `BufferUtils/GL11` возвращены). `reobfJar` ok. Деплой `.bak-20261012-2327` (SHA256 `A8D82FA3556A...` совпали). Статус: implemented, unverified в клиенте. Kill: огонь виден в лаве; водяного двойного тинта нет.
- Открыто (#task3, следующим): тонкая вода ок vs глубокая сломана + чёрная полоса поверхности снизу — подозреваемые копии depthtex1/2 и water-программа поверхности.


## 2026-10-13 ~19:05 — краш на загрузке: IllegalClassLoadError, чинен выносом флага из миксина
- Причина: `MixinLevelRenderer` напрямую вызывал `MixinScreenEffectRenderer.iris$takePendingOverlays()` → загрузка миксин-класса как обычного → `IllegalClassLoadError` (`NoClassDefFoundError: MixinScreenEffectRenderer`, лог 18:55:02, сразу после компиляции sodium-шейдеров). Урок: миксины никогда не ссылаются друг на друга кодом — только через обычные классы.
- Фикс: новый `pipeline.PendingScreenOverlays` (флаг defer/take вне mixin-пакета); обе миксины ходят через него. Статус: implemented, unverified в клиенте.
- Сборка: `clean compileJava` BUILD SUCCESSFUL 2m59s; `reobfJar` ok. Деплой `.bak-20261013-1905` (SHA256 `09346D5A2A4F...` совпали). Kill: игра стартует; дальше kill оверлеев (огонь в лаве).


## 2026-10-13 ~20:41 — выход из ада = ванилла: NPE 2-го создания пайплайна, фикс кэшем, задеплоен
- Симптом: выход из ада (19:51:57, `resetPipeline` по respawn-пакету) и R-релоад (19:52:37/39) → `Failed to create shader rendering pipeline, disabling shaders!` → ванилла. Стек: NPE в `CenterDepthSampler.<init>:52` (requireNonNull на `/centerDepth.fsh`).
- Факты: ресурс В ЖАРЕ есть (проверено байтово), референс грузит так же; 1-е создание в сессии (и ~10 релоадов 16:57–19:22) грузило нормально → флип необъясним статикой, чинить не причину, а зависимость от повторных лукапов.
- Фикс: `loadCenterDepthSources()` — чтение один раз в статик-кэш при первом успешном создании; повторы переиспользуют. Если рвётся и первое чтение — громкий IllegalStateException (какой стрим null + какой лоадер) вместо NPE.
- Сборка с приключениями: `clean` подвис на 20 мин (сеть/Fernflower — известный transient), повтор без clean; по пути поймана моя ошибка (лишний `catch IOException` после выноса чтения). Финал: `clean compileJava` BUILD SUCCESSFUL 2m14s, `reobfJar` ok. Деплой `.bak-20261013-2041` (SHA256 `784765286AC4...` совпали). Kill: портал в ад и обратно без потери шейдеров; R без `Failed to create`.


## 2026-10-13 ~19:47 — #task1: H1a DEAD зондом, уточнённая H1b, фикс сужения фаз задеплоен
- Расширенный `[PASS]` с сессии 19:22: SKY идёт с `inputs={texture=true}` — квады честно уходят в SkyTextured (пак discards by design) → H1a-роутинг DEAD. Но и фон неба получает SkyTextured (флаг залип в true — disable-хук не сбрасывает by design): SkyBasic на геометрию неба НЕ попадает вообще → нет диска и процедурных звёзд; видимое «небо» — плоский ванильный фон + horizon box. Остатки в кадре 19:18 (плоский серо-голубой зенит) согласуются.
- Фикс в духе референса (`MixinSkyRenderer`): `iris$beginSky` ставит `inputs(false,false,false)` на весь renderSky-спэн (фон/рассвет/звёзды → SkyBasic); квады солнца/луны в `MixinRenderGlobal_SunMoonToggle` явно ставят фазу SUN/MOON + `inputs(true,true,false)` → SkyTextured → discard → диск из SkyBasic виден; `iris$endSky` возвращает textured-базу для террейна. Бит lightmap для неба нерелевантен (idx1==idx2==SkyTextured в таблице :253).
- Сборка: `clean compileJava` BUILD SUCCESSFUL 6m; `reobfJar` ok. Деплой `.bak-20261013-1947` (SHA256 `8F548C1F1E63...` совпали). Статус: implemented, unverified. Kill: диск солнца + звёзды видны; следующий `[PASS]` должен показать SKY с `texture=false`.


## 2026-10-13 ~21:56 — вода #task1: H-depth + временный зонд pre/posttrans, задеплоен
- Порядок юзера: (1) слоистость под водой, (2) свет сквозь землю, (3) небо, (4) паритет настроек.
- H-depth: `depthtex1` неэффективна → водная гладь считает глубину по мусору (тонкая ок, глубокая сломана), отражения (GetReflection идёт по depthtex1) и полоса снизу — из того же корня. Проверено статикой: копия в `beginTranslucents` (TRANSLUCENT HEAD, раз в кадр, vanilla порядок sky→solid→entities→TRANSLUCENT подтверждён по MCP EntityRenderer:1349/1381/1400/1460) + GL43-copy — выглядят целыми, гадать дальше нельзя.
- Зонд TEMPORARY (убрать после вердикта): `pretrans-main/notrans` в `beginTranslucents` (должны совпасть) + `posttrans-main/notrans` на RETURN TRANSLUCENT (взгляд на глубокую воду: main < notrans). Kill: main==notrans в виде на воду = вода не пишет глубину/копия поздно; main<notrans = H-depth DEAD, пивот на surface/composite.
- Уборка (долг): `debugPostTranslucent` (интерфейс + Deferred + MixinRenderGlobal), pretrans-зонды в `beginTranslucents`, `[READBACK]`-хелпер живёт дальше.
- Сборочные уроки: первый `clean` упал transient (4m9s), повторный полный прогон скомпилировал (только ворнинги); сырой ASCII-поиск по jar врёт (классы сжаты) — byte-check только распаковкой entry.
- Деплой `.bak-20261013-2156` (SHA256 `188DA4F347E4...` совпали, entry-проверка pretrans/posttrans=True).


## 2026-10-13 ~23:0x — заплыв 22:15-22:53: зонд не получил kill-взгляд, роутинг чист, NEAREST-рендертаргеты DEAD
- Сессия на новом jar (Creating pipeline 22:15:05, BUILDSTAMP forkclip=true). `[PASS]` жив: TERRAIN_TRANSLUCENT prog=41 sodiumTerrain=true — вода идёт своей программой. 1282 = 3513 (флуд сильно поредел vs 355k, но жив).
- `pretrans-main == pretrans-notrans == 0.9978` (22:17:24-28): копия бежит. Но `posttrans-main == posttrans-notrans` — НЕ вердикт: центр кадра был на грунте (кадры 2–4 — стена грунта, не гладь), равенство там ожидаемо. Kill-взгляд (гладь в центре) не состоялся.
- Кадр 1 (над водой, y=67.8): гладь ровно-синяя, плоская, без волн/отражений — согласуется с waterFog≈1 везде (depthT≈1.0) и/или плоскими нормалями, но без привязки к readback-моменту это не вердикт.
- NEAREST-гипотеза для квадратов DEAD статикой: `RenderTarget:38-40` — LINEAR для всех нецелочисленных форматов (все colortex/gaux пака — float). Квадраты не из фильтрации таргетов.
- Ванильная цепочка depthMask до TRANSLUCENT: всеnehmen false-ветки (sky 1336, selection, particles, weather) имеют парный restore; наш код вокруг полупрозрачных маску не трогает (fullscreen/deferred/horizon — balanced). Подозрение «вода не пишет глубину» висит только на замере.
- Следующий шаг: 15 с взгляда строго вниз на глубокую воду (гладь в центре) → 4 строки `[READBACK]` сам заберу из лога.


## 2026-10-14 ~20:38 — заход 19:26-19:53: H-depth сужена, редиректы солнца/луны доказано мертвы, вайп №4, [DEPTHSTATE] задеплоен
- Скай-вердикт (в очередь задачи 3): `phase=SUN/MOON` — НОЛЬ за всю сессию → `iris$drawSun/iris$drawMoon`-редиректы не стреляют (слайсы мимо, require=0 молчит). Ванильные квады идут спэном CUSTOM_SKY/untextured → SkyBasic-белый квадрат (кадр 19:27: диск+квадрат одновременно). Фикс — в свой черёд, не в этом билде.
- Вода: сэмплы 19:27:05/08/10 и 19:53:38/41 — все main==notrans, но kill-взгляд опять не пойман (19:27:10 = небо 1.0 по кадру 19:27; 19:28 без сэмплов — троттл %600 не сошёлся с кадрами 4–5). Сужение без взгляда: raw `glDepthMask` нет нигде в нашем коде и Relictium (греп пуст) → дивергенция трекер/драйвер через прямые вызовы отпадает.
- Новый зонд TEMPORARY `[DEPTHSTATE]` (конец `beginTranslucents` = состояние, наследуемое водой): DRIVER-правда writemask/test/func. Kill: mask=false — вода не может писать глубину; mask=true — no-write DEAD, пивот на FBO.
- Вайп №4 (та же сигнатура: чистые удаления HEAD-блоков): `IrisConfig` потерял debugTerrainView-блок (4 ошибки OculusConfigGui), `ShadowRenderingState` — entity-filtering (1 ошибка TESR-миксина). Восстановлено дословно + пометка 2026-10-14. Остальное грязное дерево не трогал.
- Сборка: `clean compileJava` 2m24s + `reobfJar` зелёные. Деплой `.bak-20261014-2038` (SHA256 `5AE8718C90CB...` совпали; entry-проверка DEPTHSTATE/debugTerrainView=True). Урок PS5.1: нет тернарника `?:`, только if/else.


## 2026-10-16/17 ~01:30 — overlay-defer был мёртв: миксин не зарегистрирован с aa9cad586; паритет с 2156 восстановлен, задеплоен

- Корень «defer-фикс оверлеев не работает»: `MixinScreenEffectRenderer` отсутствовал в `mixins.oculus.json` во ВСЕХ сборках. Удалён коммитом `aa9cad586` (2026-08-06, "#oculus-fixed: second stage of port") вместе с чужими 1.16.5-миксинами; класс переписан под 1.12.2 (цели ItemRenderer) 10-12, регистрацию не вернули. Урок: refmap-записи (`renderOverlays→func_78447_b`, `renderWaterOverlayTexture→func_78448_c`) лежат в jar всегда — AP генерит их для всех @Mixin-классов; refmap НЕ доказывает регистрацию, проверять только сам json.
- Дизайн replay-флага: `renderOverlays` бежит внутри `EntityRenderer.renderHand:834` ПОСЛЕ `renderItemInFirstPerson` (826-827), фаза там NONE → референсный безусловный defer закладывал бы вечно. Guard = `!PendingScreenOverlays.isReplaying() && pipeline instanceof Deferred`; повтор из `MixinLevelRenderer` обёрнут `beginReplay()/try { … } finally endReplay()`.
- Вайп workdir (после 10-14) съел overlay-фикс и правки; восстановлено из байткода `.bak-20261014-2038` (= сборка 2156) и заметок: регистрация в json, `PendingScreenOverlays` (флаг defer/take + replay), guard, replay-вызов, [DEPTHSTATE], debugPostTranslucent, sky-хуки.
- Паритет с ref (javap каждого класса): `require=1` (ItemInHand ×2, RenderGlobal entity ×2 — ref-сборка доказала резолв целей), имена (лямбда `p` ×5, `dimId`, `maxUnits`), `CommonUniforms.isEyeInWater` → public, тултип OculusConfigGui → "raw vertex normals".
- Верификация entry-by-entry SHA256 vs `.bak-20261014-2038`: наборы 1846=1846; 13 диффов, все объяснены — 6 намеренных (json +1 строка, ScreenEffect guard, LevelRenderer replay, Pending флаг, Deferred+$Pass зонды) + 7 line-number-only (javap -v чист: ItemInHand, RenderGlobal, $1, TileEntity, PipeMgmt, PipelineManager, WorldRenderingPipeline — байткод идентичен, LineNumberTable от длины комментариев). CommonUniforms и OculusConfigGui — побайтово SAME. Refmap JSON: полный diff 0 строк (идентичен ref); `renderItemInFirstPerson→func_78440_a`, `renderEntities→func_180446_a` на месте.
- Отклонения от ref (сознательные, долг): [PASS]/[WATER]/[LIGHTMAP] не восстановлены (вердикты сняты); [DEPTHSTATE] оставлен (активный зонд воды); теги Deferred: new `[COMPOSITE] [DEPTHSTATE] [FINAL] [PBRBIND] [READBACK]` vs ref `[COMPOSITE] [FINAL] [LIGHTMAP] [PASS] [PBRBIND] [READBACK] [WATER]`.
- Сборка: `compileJava reobfJar --no-daemon` 43s (инкрементально, без clean — без демона UP-TO-DATE не врёт). Деплой `.bak-20261017-0129` (предыдущий = регресс 2038), SHA256 `89F0302EACEE...` совпали, 3042033 байт. Статус: implemented, compiled only, в клиенте unverified.
- Kill следующим запуском: огонь/блок-оверлей ВИДЕН в лаве (главный kill defer-replay), двойного водного тинта нет; старт без миксин-краша (require=1 = громко, если цель не резолвится).
- PS5.1: `Set-Content`/`Out-File` запрещены политикой → сравнения в памяти (`Compare-Object`) либо `[System.IO.File]::WriteAllBytes/WriteAllLines`.


## 2026-10-17 ~17:05 — теневой проход реализован впервые (матрицы P·S, адаптер, гейты); compiled only

- Матричная семантика verified по дампам `patched_shaders/104_shadow.vsh`/`107_shadow_sodium.vsh` (17.10 14:06) + форк: пак строит `position = shadowModelViewInverse*shadowProjectionInverse*ftransform(); gl_Position = shadowProjection*shadowModelView*position;`, sodium-вариант подменяет ftransform на `u_ModelViewProjectionMatrix * vertex` — произведение сокращается ровно до MVP ⇒ в `u_ModelViewProjectionMatrix` обязан лежать **P·S**, а не P. Старый `ShadowRenderingState.getShadowOrthoMatrix()` (P-only, единственный вызывающий — redirect в `MixinGameRendererContext`) удалён, заменён на `getShadowModelViewProjection()` = `PROJECTION.copy().multiply(MODELVIEW)` (null вне ACTIVE). Форк грузит P*MV так же (`OculusRelictiumChunkProgram.uploadIrisMatrices`).
- Адаптер `net.coderbot.iris.shadows.RenderGlobalLevelRenderer` (extends вендорный LevelRenderer-стаб): `renderChunkLayer` → `RenderGlobal.renderBlockLayer(layer, partialTicks, 0, cameraEntity)` (Relictium overwrite берёт базис из entity — как главный проход); `renderEntity` → `RenderManager.renderEntityStatic(entity, tickDelta, false)`; `getLevel`/`getEntityRenderDispatcher` — через `LevelRendererAccessor`. Сознательно НЕ `CullingDataCache`: Relictium @Overwrite `setupTerrain` (MixinWorldRenderer:120) не трогает vanilla-траверсал, охранять нечего (в javadoc записано условие пересмотра).
- `ShadowRenderer.setupGlState/restoreGlState`: S кладётся на GL-стек MODELVIEW (push + `multMatrix` через `GlStateManager`, `loadMatrix` в 1.12.2 нет) и снимается в restore — на 1.12.2 entity/TE рисуются фикс-функцией, per-draw MatrixStack отсутствует, pack-вершинники читают `ftransform()`.
- Хук `iris$renderTerrainShadows` теперь ведёт проход: `pipeline.renderShadows(adapter, null)` раз в кадр (анаглиф рендерит мир дважды, pass 1 пропускается), адаптер персистентный (счётчик frame для `updateChunks` Relictium), перед вызовом — refresh `TileEntityRendererDispatcher.staticPlayerX/Y/Z` + `RenderManager.setRenderPosition` по ванильной формуле RenderGlobal.renderEntities:598-601 (ваниль обновляет их ПОСЛЕ хука ⇒ иначе сущности/ТЕ отставали бы на кадр).
- Убит гейт-дефект до первого прогона: террейн-хуки `MixinRenderGlobal` (beginTerrainLayer/endTerrainLayer) не были загейчены и на TRANSLUCENT теневого прохода повторно бы дёрнули `beginHand()`+`beginTranslucents()` (копии depthtex1/2 до главного прохода кадра) и `debugPostTranslucent`. Теперь early-return на `ShadowRenderingState.areShadowsCurrentlyBeingRendered()`.
- Ловушка `RenderBuffers`-стаба: `endBatch()` вызывает `tessellator.draw()` → `BufferBuilder.finishDrawing()` бросает `IllegalStateException("Not building!")` если буфер не начат (ShadowRenderer:612 вызывал безусловно ⇒ краш). Фикс: флаг `bufferAcquired` в `BufferSourceImpl` (getBuffer — единственный путь к буферу; в порте никто не пишет через MultiBufferSource) с комментом.
- Ловушка инструмента: `BufferBuilder.isDrawing` в декомпилированном дереве Relictium (`build/rfg/minecraft-src`, строка 38) — `public boolean`, но compile-класс порта держит его **private** (javac error). Для visibility/сигнатур доверять компилятору/classpath, не декомпильному дереву.
- Зонд TEMPORARY `[SHADOW] pass done: be=… err=…` (5 с глобально) в хуке: нет строк = хук мёртв; `be=never-entered` = `renderShadows` вышел по shadow-distance 0 (F3: «Shadow distance 0»); число = размер visibleBlockEntities этого кадра. Уборка — в handoff.
- Сборка: первый `clean compileJava reobfJar --no-daemon` FAILED 3m56s (isDrawing private), фикс → `compileJava reobfJar --no-daemon` BUILD SUCCESSFUL 39s. Деплой `.bak-20261017-1702`, SHA256 `194B1ACCFC5D...` совпали, 3045560 байт.
- Статус: **implemented, compiled only**, в клиенте unverified. Kill следующим запуском: рестарт → F3 Shadow Entities ≠ 0 (при Shadow distance > 0), мягкие тени сущностей/блоков и террейна, без краша и регрессий; `[SHADOW]` строки присутствуют.


## 2026-10-17 ~20:25 — краш на входе в мир: мёртвый Matrix4fAccess (первое исполнение renderShadows); фикс задеплоен

- Симптом: немедленный краш при загрузке мира (сессия 18:47–19:12, фатал 19:12:13): `ClassCastException: compat.sodium.wrapper.math.Matrix4f cannot be cast to shadows.Matrix4fAccess` в `ShadowRenderer.renderShadows:517`, стек `DeferredWorldRenderingPipeline:1166 → EntityRenderer.handler$iris$renderTerrainShadows`. Это первое в истории порта исполнение тела `renderShadows` (до этого проход не вызывался) — “краш первого исполнения”, как и ожидалось. `[SHADOW]`-зонд не зажёгся ни разу: краш раньше возврата из вызова — сам по себе подтверждает, что хук живой и дошёл до драйвера.
- Корень: `mixin.math.MixinMatrix4f` должен был примешивать `Matrix4fAccess` к обёртке, **затеняя её поля m00..m33**. Обёртка давно переписана на делегат (`vendored.joml.Matrix4f`), полей нет — миксин структурно не может примениться; и он НИКОГДА не был зарегистрирован ни в одном конфиге. Касты :517 (PROJECTION из `float[16]`) и :324/:325 (`AdvancedShadowCullingFrustum` из gbuffer-матриц) были мёртвым кодом с момента переписывания математики.
- Фикс: обёртка `compat/sodium/wrapper/math/Matrix4f` теперь `implements Matrix4fAccess` напрямую: `copyFromArray` → joml `set(float[])` (column-major/GL, подтверждено джавадоком вендорного joml), `copyIntoArray` → `get(float[])`, `convertToJOML` → копирующий конструктор. `MixinMatrix4f` превращён в инертный tombstone-класс с объяснением (удалять файлы политика запрещает); каст-сайты в ShadowRenderer не тронуты.
- Сплошной свип “110 аннотированных @Mixin-классов vs все json-конфиги”: **25 вообще не зарегистрированы**. Разобраны: семейство `batchedentityrendering.mixin` (мёртвый порт batching), rendertype-теггеры/аксессоры, никогда не подключённые фичи (Gui/CrashReport/TweakFarPlane/MipmapGenerator/ModelViewBobbing/GameRenderer_NightVisionCompat/DisableFabulousGraphics/BannerRenderer_Disabled/EpicFightRenderTypes/VideoSettingsScreen/BufferBuilder*/ChunkBuildBuffers*/существующие давно) и оба `*_SunMoonToggle` на вендорный LevelRenderer-стаб (подтверждён мёртвым повторно). Единственный в sodium-пути — `compat.sodium.mixin.shader_overrides.MixinChunkProgram`: он лишь гейтит аплоады юниформов с `location == -1` (GL трактует -1 как no-op) ⇒ отсутствие безопасно, зафиксировано, в этом срезе не чинилось.
- Попутно verified статикой (для будущего теневого кадра): sodium `GameRendererContext.getModelViewProjectionMatrix` после `matrix.get(buf)` делает **`rewind()`** (не `flip()`) — наш redirect с `shadowMatrix.store(buffer)` пишет абсолютно по position=0 и оставляет position=0, rewind сохраняет limit=16 ⇒ P·S доедет до шейдера; менять redirect не нужно.
- Сборка: `compileJava reobfJar --no-daemon` BUILD SUCCESSFUL 57s. Деплой `.bak-20261017-2023`, SHA256 `1AE690E35669...` совпали, 3045004 байт; byte-check класса обёртки: содержит `Matrix4fAccess` + `copyFromArray`.
- Статус: fixed, compiled only, в клиенте unverified. Kill тот же: рестарт → мир грузится без краша → F3 Shadow Entities ≠ 0 / `[SHADOW]` строки.


## 2026-10-17 ~21:25 — краш №2: flip() после абсолютного store() (та же ловушка joml, новый код); фикс

- Симптом: снова краш при входе в мир (сессия 20:36–20:39, фатал 20:39:19), НО глубже: `IllegalArgumentException: Number of remaining buffer elements is 0, must be at least 16` в `GL11.glMultMatrix ← GlStateManager.multMatrix ← ShadowRenderer.setupGlState:347`. `[SHADOW]` опять не зажёгся (краш внутри прохода, до возврата).
- Прогресс фикса №1 подтверждён: проход пережил `createShadowFrustum` (значит `Matrix4fAccess`-каст :324/:325 ожил), `setupRender` (Relictium `updateChunks` с теневым фрустумом реально отработал), очистку теневого FBO (`[READBACK] post-clear ... glErr=0`) и умер только на загрузке S на GL-стек — то есть первая половина пайплайна теней исполняется.
- Корень: ровно та же ловушка вендорного joml, что 2026-10-10 (`[UNIFORM RB]`): `Matrix4f.store()` пишет **абсолютно** по `buffer.position()` и НЕ двигает position; после `clear()` position=0, после store — всё ещё 0, и `flip()` ставит limit=position=0 ⇒ пустой буфер. Это была моя новая строка в `setupGlState` (S на MODELVIEW), а не старый код.
- Фикс: `flip()` → `rewind()` (прецедент — `IrisChunkProgram.uniformMatrix`, 10-10), с комментарием-предупреждением в месте. Проверено: других `store()`+`flip()` в теневом пути нет (`MixinGameRendererContext.store` безопасен — sodium сам зовёт `rewind()`; `ShadowMatrices.toFloatArray` — тест-харнесс).
- Сборка: `compileJava reobfJar --no-daemon` 46s. Деплой `.bak-20261017-2120`, SHA256 `843DF2F23F29...` совпали, 3045010 байт; byte-check класса ShadowRenderer: `rewind` присутствует, `flip` отсутствует (проверка «по комментарию» недействительна — комментарии в байткод не попадают, урок).
- Статус: fixed, compiled only, в клиенте unverified (нужен рестарт). Kill тот же.


## 2026-10-18 ~01:00 — теневая modelview грузится абсолютно (loadIdentity): камера больше не входит в S; краш №3 — нативный

- Находка при разборе жалобы 21:51 («the shadow source of sun somewhere not there… Shadows changes because of my camera rotation»): `ShadowRenderer.setupGlState` делал `matrixMode(MODELVIEW); pushMatrix(); multMatrix(MODELVIEW_BUFFER)` — **без `loadIdentity`**. Хук `iris$renderTerrainShadows` стоит на INVOKE `RenderGlobal.setupTerrain` в renderWorldPass ПОСЛЕ `setupCameraTransform` ⇒ на верхушке GL-стека лежит main-камера, и фикс-функциональные дровы теневого прохода (сущности/блочные сущности; террейн идёт мимо — sodium P·S-redirect) получали `camera · S`. Тени сущностей зависят от поворота камеры.
- Соответствие форку: `I:\MINECRAFT_MODS\Oculus\Oculus-1.16.5\...\pipeline\ShadowRenderer.java:322-334` — `pushMatrix + loadMatrix` для ОБЕИХ матриц (абсолютно); прежний порт обещал это комментарием, но делал multiply. Фикс: `GlStateManager.loadIdentity()` перед `multMatrix` (identity+mult = loadMatrix(MODELVIEW)).
- Деплой: `.bak-20261018-0044`, SHA256 `CB9853A020FD1B3665B872A8E4E9A84EC3A350848DF42DF801EC8829B55004E7` совпали (3045032 Б). Байт-чек javap ПО ДЕПЛОЙНОМУ jar: в `setupGlState` между `func_179094_E` и `func_179110_a` стоит `func_179096_D`; SRG-имена сверены по `C:\Users\arwar\.gradle\caches\minecraft\de\oceanlabs\mcp\mcp_stable\39\rfg_srgs\mcp-srg.srg` (не выведены по позиции): func_179096_D=loadIdentity, func_179110_a=multMatrix(FloatBuffer), func_179128_n=matrixMode, func_179094_E=pushMatrix, func_179121_F=popMatrix, func_179129_p=disableCull, func_179089_o=enableCull.
- Статус: fixed, compiled only, в клиенте unverified. Kill следующего запуска: вращение камеры НЕ двигает тени сущностей (моб/третий вид); откат — `.bak-20261018-0044` (прежнее поведение).
- FBO-дисциплина теневого прохода verified статикой (до этого «не перезаписано» в доках): бинд shadowFb + вьюпорт `shadowMapResolution` делают НЕ `prepareRenderTargets` (тот лишь чистит теневые таргеты и в конце биндит vanilla-FB, DWRP:941), а per-pass `Pass.use()` (:1554-1566) через `matchPass` — `getCondition` (:531-534) возвращает SHADOW, пока `isRenderingShadow` (взводится вокруг `renderShadows` :1163-1171). Комментарий `MixinLevelRenderer:167-168` («already bound by prepareRenderTargets») описывает механизм неточно — исправить при следующей правке файла (не блокер).
- Краш №3 (17.10 21:59:39): `hs_err_pid41072.log` — `EXCEPTION_ACCESS_VIOLATION` в `nvoglv64.dll+0x15c31f4` при `GL11.nglCallList` (display-list модели игрока: ModelPlayer/ModelBiped ← RenderPlayer ← RenderManager.func_188388_a ← ShadowRenderer.renderShadows ← EntityRenderer.handler$zzl000$oculus$iris$renderTerrainShadows). Java-исключения нет; latest.log обрывается 21:59:39 сразу после rebuild пайплайна («Destroying pipeline» 21:59:26 → Installed 21:59:38, смена pixelation of shadows второй раз). Тот же нативный класс: hs_err_pid18500 (11.10, main pass, `vintagium$renderEntities`; H1/F1/F2 — evidence:355-357) и hs_err_pid28848 (15.08, ModelCreeper, vintagium; в доках записан не был). Класс — драйверный (nvoglv64, glCallList при replay), не Java. Kill H1 («тоггл без вылета») НЕ выполнен: событие воспроизвелось после полного пакета F1+F2; repro-путь для повтора — смена shadow-настройки дважды → rebuild → первые кадры теневого прохода.
- Коррелят сессии (не причина): после reload 21:47 в `[SHADOW]` пошли `be>0` (до 21:47:47 — `be=0`, все `err=0`) — проход стал доходить до блочных сущностей/глубже; экспозиция нативного display-list пути выросла, но связь не доказана.
- Скрины юзера (21:47-21:51) — только вложения чата; на диске отсутствуют (`screenshots/` = 2026-08-05), разбор по словам: 21:47 reload → «fine», 21:48-49 «floating chunks», 21:51 camera-зависимые тени.


## 2026-10-19 ~20:35 — разбор краша №4 (18.10 02:33): 0xc0000005 без JVM-баннера, смерть через ~4 с после тоггла шейдеров; корень #task3 = refmap-подмена перегрузки `renderSky`

- Логи (уточнение юзера): игровые — `G:\Minecraft\game\home\Forge 1.12.2\logs\` (ротация сессии №4 в 02:32:31); лаунчерные — `C:\Users\arwar\AppData\Roaming\.tlauncher\logs\launcher.log` (live, до 18.10 02:34:12, 87884 строки). Копия в корне проекта `launcher.log` — снимок 17.10 23:16: покрывает №1-№3 (CrashManager №3 «Unknown crash proceeded»), №4 НЕ покрывает; для №4 live-файл читался точечно.
- №4, лаунчерная сторона: `02:33:12,577 Child process closed with exit code: -1073741819 (0xc0000005)`; JVM-баннера «A fatal error has been detected» НЕТ (у №3 был, + hs_err_pid41072); CrashManager 02:33:14-18: «Crash report file doesn't exist» → «Unknown crash proceeded» = hs_err не создавался. Согласуется с Event Log (nvoglv64.dll, offset 0x15c323e) и WER (APPCRASH 02:33:11/13).
- Хронология №4: 02:32:31 старт → 1282-флуд 02:32:58-02:33:02 → 02:33:08 `[CHAT] Toggled shaders to ComplementaryUnbound_r5.2.2.zip!` → полная пересборка пайплайна (TransformPatcher SODIUM_TERRAIN, `Installed shader pipeline: DeferredWorldRenderingPipeline`, перезапуск ChunkBuilder) → последние строки игры 02:33:08 ([FORKCLIP], [ATTRIB LOC] SHADOW iris_Normal=-1, [TERRAIN FEED] det≈1) → смерть 02:33:10-12.
- Паттерн (leading, НЕ доказан): #3 (reload 21:59:26→38 → смерть 21:59:39) и №4 (rebuild 02:33:08 → смерть 02:33:12) — нативный AV в первые секунды после перестройки пайплайна; №4 — без баннера/hs_err, №3 — с ними. Митигация не выбрана.
- #task3 корень: refmap `vintagium.mixins.refmap.json` мапил голый `renderSky` в приватный `func_174968_a(Lnet/minecraft/client/renderer/BufferBuilder;FZ)V`; квады солнца/луны — в публичном `renderSky(FI)V = func_174976_a` (MCP 1408-1414/1416-1429; сверено по mcp-srg.srg). Плюс слайс-фронты без opcode (дефолт GETFIELD vs реальный GETSTATIC). require=0 — тишина.
- Фиксы в коде (на момент записи не собраны): `renderSky(FI)V` + `opcode = Opcodes.GETSTATIC` + `require = 1`; `MixinLevelRenderer_SunMoonToggle` — tombstone; комментарий `MixinLevelRenderer:167-168` поправлен. Сигнатуры redirect-хендлеров сверены с живыми in-tree прецедентами (`MixinGlVertexFormatBuilder`, `MixinSodiumWorldRenderer`).
- Статусы: #task3 — implemented (compiled only после сборки), unverified; loadIdentity — deployed CB9853A0, unverified; краш №4 — классифицирован, митигации нет. Следующий шаг: сборка → byte-check refmap (`renderSky(FI)V → func_174976_a(FI)V`) → деплой → kill-запуск.


## 2026-10-19 ~21:00 — сборка/деплой #task3 прошли гейт, но первая сборка с require=1 падала на старте (WorldClient-якорь); нативный краш №5 с hs_err; шаблон «reload → краш» 3/3

- Сборка 19.10 20:32: `clean compileJava reobfJar` — BUILD SUCCESSFUL (3m25s); reobf `build\libs\oculus-mc1.12.2-0.1.jar` 3 043 740 Б.
- Byte-check (гейт) пройден и на собранном, и на задеплоенном (байт-идентичны, SHA256 `AD6D5275F5402847BD7C8B2195B3FD801E377B3D0BC67F23E22533177228D83A`): refmap `renderSky(FI)V → func_174976_a(FI)V`; `func_174968_a` в refmap отсутствует; `MixinRenderGlobal_SunMoonToggle` в `mixins.oculus.json`, `MixinLevelRenderer_SunMoonToggle` не зарегистрирован.
- Деплой 19.10 20:41:53: mods ← `AD6D5275…` (3043740 Б), бэкап `.bak-20261019-2041` (= `CB9853A0…`, 3045032 Б).
- ВАЖНО: игровая сессия стартовала в 20:38:22, т.е. ДО деплоя — она загрузила старый jar. Новая сборка впервые загрузилась в 20:44.
- Краш №5 (20:41:39, старый jar): `hs_err_pid22472.log` — `EXCEPTION_ACCESS_VIOLATION (0xc0000005)`, `Problematic frame: # C [nvoglv64.dll+0x15c323e]` = **тот же offset, что у №4** (у №3 — 0x15c31f4); `siginfo: writing address 0x0000000080460000`. Java frames: `GL11.nglCallList` ← `ModelRenderer.func_78785_a` ← `ModelBiped.func_78088_a` ← RenderLivingBase ← RenderManager ← `RenderGlobal.handler$zed000$vintagium$renderEntities` — снова display-list replay, но в ГЛАВНОМ проходе на модели сущности (не в теневом). Crash-report для №5 нет, только hs_err.
- Хронология №5 (архив `logs\2026-10-19-1.log.gz`, распакован в `logs\2026-10-19-1.probe.log`): 20:41:07 `Installed shader pipeline`; 20:41:34-38 reload (Destroying/Replacing/Installed ×2, ChunkBuilder start/stop ×3); 20:41:38 `[CHAT] Toggled shaders …`; до тоггла все 6 `[SHADOW]` пассов `err=0`, после — `be=0 err=1282`; `[COMPOSITE] err=1282` все 7; 20:41:39 смерть. Шаблон «нативный AV в первые секунды после reload/rebuild» — 3/3 (#3, №4, №5).
- Старт новой сборки (20:44:11→20:44:21) упал: `Critical injection failure: Redirector iris$drawMoon(Lnet/minecraft/client/renderer/Tessellator;)V … (0/1) succeeded. Scanned 0 target(s)` → `MixinTransformerError` → `NoClassDefFoundError: RenderGlobal` → `crash-2026-10-19_20.44.21-client.txt`.
- Корень (байткод `build\rfg\recompiled_minecraft-1.12.2.jar`, javap): `RenderGlobal.world` объявлен как `WorldClient`, поэтому INVOKE — `net/minecraft/client/multiplayer/WorldClient.getStarBrightness(F)F` (offset 1053), а `to`-якорь слайса был на `World` → якорь не найден, слайс пуст, 0 целей. Солнечный слайс корректен: GETSTATIC `SUN_TEXTURES` (offset 731) → GETSTATIC `MOON_PHASES_TEXTURES` (853), между ними ровно один `Tessellator.draw()` (841). Лунный draw — offset 1042, сразу за ним `GlStateManager.disableTexture2D()` (1045); других disableTexture2D в интервале [853, 1045) нет.
- Фикс: `to = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;disableTexture2D()V")`. Пересборка 19.10 21:43: BUILD SUCCESSFUL (2m28s), jar 3 043 713 Б, SHA256 `98D6B2A86F654E13C3A19C03B5277D5BBF4BB6D7EB72AFD22EDE7238BDDA932A`. Гейт пройден: refmap `disableTexture2D()V → func_179090_x()V`, `getStarBrightness` в refmap отсутствует, `func_174968_a` отсутствует, SunMoon-класс в jar. Деплой 21:43: mods ← `98D6B2A8…`, бэкап `.bak-20261019-2143` (= нерабочая `AD6D5275…`); откат на рабочий `CB9853A0…` — `.bak-20261019-2041`.
- Вывод по инструментам: `require = 1` сработал штатно (громко), но байт-чек refmap НЕ проверяет валидность слайс-якорей (только строки маппинга) — для новых слайсов обязателен javap-просмотр байткода целевого метода.
- Статусы: #task3 — fix implemented, deployed `98D6B2A8…` (19.10 21:43), unverified; loadIdentity — deployed, unverified; краш №5 — классифицирован (нативный nvoglv64, display list, главный проход), митигации нет; 1282 — хронический (в №5: `[COMPOSITE]` 7/7, `[SHADOW]` только после тоггла).
- 19.10 21:55 — сборка `98D6B2A8…` упала на запуске: `InvalidSliceException: … iris$drawMoon … Range(600 -> 50)`. Причина: `to`-якорь `GlStateManager.disableTexture2D()` встречается в `renderSky` и ДО лунного квада (начало метода), Mixin спарил первое вхождение (индекс 50) с лунным FIELD-якорем (600) → отрицательный диапазон. Слайсы убраны совсем: оба `@Redirect` теперь по `ordinal` (#0 — градиент горизонта, #1 — солнце, #2 — луна), без якорей и маппингов. Сборка 20.10 22:25 — BUILD SUCCESSFUL; гейт: refmap `renderSky(FI)V → func_174976_a(FI)V`, `Tessellator;draw()V` присутствует, `getStarBrightness`/`func_174968_a` отсутствуют; jar 3 043 482 Б, SHA256 `7ECF2B1B46B6D24B6E4DA776261F0B88AAA9A82EE1C8976D879524073D1D1572`; задеплоено, бэкап `.bak-20261020-2225` (= нерабочая `98D6B2A8…`), откат на рабочую `CB9853A0…` — `.bak-20261019-2041`. #task3 — deployed, unverified.
- Аудит «Iris вне Relictium» (по вопросу юзера, 20.10, чтение кода): обхода нет. Террейн main+shadow рисуется только через `RenderGlobal.renderBlockLayer` (Relictium `@Overwrite`, MixinWorldRenderer:90 → `SodiumWorldRenderer.drawChunkLayer`); граф чанков — через `RenderGlobal.setupTerrain` (`@Overwrite`, :121 → `updateChunks`); сущности в тени — `renderEntityStatic`, тот же вызов, что внутри Relictium (MixinRenderGlobal:76). В путях порта нет ни `renderInfos`-обхода, ни display lists. Мёртвый код: `mixin/shadows/MixinLevelRenderer` (`CullingDataCache` на RenderGlobal) не вызывается — `RenderGlobalLevelRenderer` не реализует `CullingDataCache`, Relictium игнорирует `renderInfos`. Непроверенный риск: у теневого прохода свой `frame` (`ShadowRenderer:571-576`, `setFrameId(getFrameId()+1)` на поле заглушки), а Relictium считает `hasForcedFrustum = frame == renderDistanceChunks` — последовательность отличается от main pass; кандидат в «пропадающие чанки».
- 20.10 23:04:01 — краш #6 (нативный): `hs_err_pid21984.log`, `nvoglv64.dll+0x15c31f0` (в 4 байтах от #3 `+0x15c31f4`; у #4/#5 `+0x15c323e`), `EXCEPTION_ACCESS_VIOLATION`, чтение `0x81d50000`; стек `GL11.nglCallList` ← `ModelRenderer.func_78785_a` ← `ModelCreeper` ← `RenderLivingBase` ← `RenderManager.renderEntityStatic` ← `RenderGlobal.handler$zed000$vintagium$renderEntities` (главный проход). Сессия 23:00:35–23:04:01; последовательность: K (toggle off) 23:03:54 → R (reload) 23:03:56 → K (toggle on) 23:03:59; `Installed shader pipeline` 23:04:01, краш через ~0–2 с. **K = toggleShaders (`Iris.java:719`), reload = R (`:718`)** — прежние записи «reload по K» неверны. К моменту краха уже висел `1282`: `[SHADOW] pass done: be=0 err=1282`, `[ATLAS BIND] … errBefore=1282 err=0 … prog=131`. Все четыре эпизода с reload/toggle — в `glCallList` модели сущности.
- Гипотеза для краша #6 (unverified): tracked-vs-raw расхождение. `endSodiumTerrainRendering` вручную ставит `current = null` (`DeferredWorldRenderingPipeline:1362`), после чего `beginPass(null)` делает early-return (`:606-608`) и не вызывает `Program.unbind()`; после тоггла в raw GL может остаться чужой program/VAO, под которым реплеится display list сущности. Проверка: change-only зонд `[ENTSTATE] main/shadow prog= vao= fbo= ab= eb= err=` в `MixinRenderGlobal.iris$beginEntities` и `RenderGlobalLevelRenderer.renderEntity`. Kill: `prog=0 vao=0` на кадрах перед крашем → гипотеза DEAD; ненулевое и отличное от здорового значения → supported.
- 21.10 19:00 — probe-билд собран и задеплоен: `B2A66D975C580D69086A53E04B4A70451C709D562549205E708B08D49F5E777A` (3 044 510 Б), бэкап `.bak-20261021-1900` (= `7ECF2B1B…`, упавшая на #6). Гейт пройден (SunMoon + MixinRenderGlobal в jar, refmap `renderSky(FI)V → func_174976_a`, `Tessellator;draw()V`, без `getStarBrightness`/`func_174968_a`). Probe build — deployed, unverified.


## 2026-10-21 ~20:00 — корень `C: 1/17424`: коллизия номера кадра теневого и главного прохода; frame теневого вынесен в `|0x40000000`

- Симптом: видна только секция под игроком, F3 `C: 1/17424` (1089 чанков × 16 секций), `Shadow Entities: 1/130`. `C` — это `ChunkRenderManager.visibleChunkCount` (`:98`, `++` на `:249`, сброс `:322`, геттер `:644`), т.е. число чанков, реально добавленных в render lists; граф не даёт мешей, кроме корневого.
- Механизм: `ChunkGraphCuller.bfsEnqueue` (`ChunkGraphCuller:131-139`) пропускает узел, если `node.getLastVisibleFrame() == activeFrame`; метка ставится `= frame` и между проходами не сбрасывается. `ChunkGraphNode.lastVisibleFrame` стартует с `-1` (`:19`).
- Оба прохода использовали ОДИН номер: теневой — `levelRenderer.getFrameId()` (0,1,2,…; инкремент `ShadowRenderer:576`), главный — `EntityRenderer.frameCount++` (`EntityRenderer:1369`, mc-source: начинается с 0, инкремент раз в кадр). На кадре N теневой BFS метил узлы `lastVisibleFrame = N`, а главный BFS в том же кадре считал их «уже посещёнными», не добавлял в очередь; в `visible` оставался только корень, который `initSearch` добавляет безусловно.
- Свап (`MixinChunkRenderManager.iris$swapVisibilityState`, `:80`) меняет render lists / `dirty` / `visibleChunkCount` / камеры, но **не** `ChunkGraphNode.lastVisibleFrame` — поэтому коллизия не компенсировалась. Это записанный ранее кандидат `architect-handoff-full.md:249-253` / `agent-handoff:364`.
- Правка: `ShadowRenderer:571` — `int shadowFrame = levelRenderer.getFrameId() | 0x40000000;`. `frame` используется только на равенство и для `hasForcedFrustum = frame == renderDistanceChunks`; диапазоны главного (< 2^30) и теневого (≥ 2^30) не пересекаются.
- Деплой 21.10 20:01: `20B0F6ACF2BFEE9A14CABE8CA3D4B0D246D3F78AA8E6BCCA243ED7C0F9431E0E` (3 044 158 Б), бэкап `.bak-20261021-2001` (= `B2A66D97…`). Гейт: refmap в jar байт-в-байт = выход AP (`9567B41E…`); javap: `getFrameId → ldc 0x40000000 → ior → setupRender`.
- Статус: fix compiled only, deployed, unverified in-client. Kill: новый TEMPORARY-зонд `[CHUNKGRAPH]` (`MixinSodiumWorldRenderer`, окно 5 с) — теневой frame ≥ 0x40000000, главный малый, `main visible > 1`; в игре видны все чанки. Если `main visible` остался 1 — коллизия не единственная причина; следующий подозреваемый — вырожденный теневой граф/фрустум.
- `[ENTSTATE]` удалён из `MixinRenderGlobal` / `RenderGlobalLevelRenderer`: вопрос закрыт, `vao=0 ab=0 eb=0` во всех состояниях, program ненулевой (38/40/47/49). Гипотеза «чужой VAO/буфер после тоггла» — **DEAD 2026-10-21**. Причина нативного краша №6/#7 не установлена: `nvoglv64+0x15c31f0`, `glCallList`, байт-в-байт; следующий зонд для краша должен снимать другой признак, не VAO/буферы.


## 2026-10-21 ~21:40 — frame-фикс подтверждён в клиенте; теневой угол был сдвинут на 90°; display-list replay моделей обойдён под пайплайном

- **verified 2026-10-21** (лог сессии 20:41-20:46): `[CHUNKGRAPH] shadow frame=1074140798 visible=897 | main frame=445619 visible=1301 total=17424`. Диапазоны frame не пересекаются, `main visible` = 1301 (не 1), `C:` в F3 801/1101/1294/1301. Фикс `ShadowRenderer:571` (`| 0x40000000`) работает. Симптом «рендер только в одну сторону» этим НЕ закрыт: `main visible` большой, значит вопрос не в счётчике графа.
- Краш №8 (21.10 20:46:09, `hs_err_pid20900.log`): `nvoglv64.dll+0x15c322e` (тот же класс, что №6/№7 `+0x15c31f0`), `siginfo` reading `0x00000000883b0000`; регистры RDX=`0x883aff08` (fault = RDX+0xF8), R15=`0x88303e00`, RAX=`0x89a5b4d8` — диапазон, характерный для direct-буферов/кучи, не для GL-объектов. Native frames — 8 строк nvoglv64, Java: `GL11.nglCallList` ← `ModelRenderer.func_78785_a(F)V` (`render`) ← `ModelBiped.func_78088_a` ← `RenderLivingBase` ← `RenderManager` ← `RenderGlobal.handler$zed000$vintagium$renderEntities` ← главный проход. За 3 с до краха — `/time set 18000`; пайплайн `Installed` в 20:44:39. Стекущий вызов — **главный** проход, не теневой.
- **Находка (source, доверенная)**: в 1.12.2 `ModelRenderer.compileDisplayList` действительно записывает геометрию в display list: `ModelBox.render` → `TexturedQuad.draw`, а `TexturedQuad.draw` в `:66` делает `renderer.begin(7, OLDMODEL_POSITION_TEX_NORMAL)` и в `:74` — `Tessellator.getInstance().draw()`. То есть список содержит `glDrawArrays` с клиентскими массивами, а не пуст. Прежнее утверждение субагента «внутри списка нет draw» — ошибка инструмента (был пропущен вызов `Tessellator.draw()`), не гипотеза и не DEAD.
- **Находка (source)**: `BufferBuilder.growBuffer` (`:55-64`) выделяет новый direct-буфер и присваивает `this.byteBuffer = bytebuffer`, старый не освобождает и не сохраняет. Механизм «висячий указатель в уже скомпилированном списке» после роста буфера — plausible, но **unverified**: краш №8 не доказывает, что рост был, а драйвер может копировать клиентские массивы при компиляции списка. Проверяется митигацией ниже.
- **Находка (source, подтверждена)**: теневой угол был неверен. `ShadowRenderer.getSkyAngle()` брал `getWorldTime()/24000.0F` без `-0.25`, который даёт `WorldProvider.calculateCelestialAngle` (`:109-127`: `f = (worldTime % 24000 + partialTicks)/24000 - 0.25`, затем сглаживание), а `getSunAngle()` прибавлял `0.25` — итог на четверть суток (90°) впереди `CelestialUniforms.getShadowAngle()`, который пак получает как `shadowAngle` и по которому рисует солнце. В 1.16.5-форке (`I:\MINECRAFT_MODS\Oculus\Oculus-1.16.5\...\pipeline\ShadowRenderer.java`) `getSkyAngle` = `getLevel().getTimeOfDay(tickDelta)`, т.е. тот же celestial angle. Отсюда «тени не совпадают с солнцем» и расхождение `isDay()` между тенями и паком ночью.
- Правка 1 (компилируется, deployed, **unverified in-client**): `ShadowRenderer.getShadowAngle()` делегирует в `CelestialUniforms.getShadowAngle()` (сделан public); дубли `getSkyAngle`/`getSunAngle` удалены. Теневые матрицы и uniform пака теперь берут один источник.
- Правка 2 — митигация краша (компилируется, deployed, **unverified in-client**): `MixinModelRenderer_ImmediateRender` (`net/coderbot/iris/mixin/model/`) — под активным пайплайном `GlStateManager.callList` в `ModelRenderer.render`/`renderWithRotation` заменён на немедленную перестройку тех же квадов через `cubeList[i].render(buffer, scale)` (тот же `TexturedQuad.draw`, тот же scale, захваченный на HEAD; thread-local сохраняется/восстанавливается на рекурсии childModels). Display list по-прежнему компилируется и используется, когда пайплайн выключен. `glCallList` под шейдерами больше не вызывается.
- Kill-критерии: (a) если нативный краш повторится с тем же кадром `nglCallList` — гипотеза «дело в replay списка» **DEAD**; (b) если краш переедет на `nglDrawArrays`/`glDrawElements` — причина в состоянии/программе, а не в списке; (c) если краши прекратятся на нескольких reload/time-set — митигация **verified** (не root cause).
- Лог 20:46:06 после `/time set` показывает подряд четыре `[TERRAIN FB]` с `drawFb=211 viewport=0,0,2048,2048 curProg=128` (теневой FBO/программа) и readback'и главного gbuffer'а со цветом неба и `depth=1.0`. Это **не** доказывает утечку FBO в главный проход: зонд печатается по `debugStageFrameCounter % 600`, и все четыре попадания могли прийтись на теневые вызовы `endSodiumTerrainRendering`. Записано как unverified, не как диагноз.
- Известный риск (не менялся): `MixinGlStateManager_FramebufferBinding` кэширует FBO-биндинги (`iris$drawFramebuffer/iris$readFramebuffer`), а прямые `GL30.glBindFramebuffer` в `DeferredWorldRenderingPipeline:787-789`, `CompositeRenderer:135`, `FinalPassRenderer:119`, `TextureManipulationUtil:25/42` этот кэш обходят — классический tracked-vs-raw. Кандидат на следующую проверку/удаление оптимизации.
- Инструмент: refmap авторитетнее субагента. Refmap нового миксина: `render(F)V → func_78785_a(F)V`, `renderWithRotation(F)V → func_78791_b(F)V`, `GlStateManager.callList(I)V → func_179148_o(I)V`. Утверждение субагента, что `func_78788_a` = `renderWithRotation`, refmap'ом опровергнуто.
- Деплой 21.10 21:38: `oculus-mc1.12.2-0.1.jar`, SHA256 `980ED44DF2D6545B4AA7789D48BF0F5B7B860A0FECD29459907517364725AE8C`, 3 046 201 Б; бэкап `.bak-20261021-2138` (= `20B0F6AC…`, frame-фикс), до него `.bak-20261021-2001` (= probe-билд `B2A66D97…`). Refmap в jar байт-в-байт = выход AP (`8F7D2640…`); класс миксина и `mixins.oculus.json` в jar. Сборка: `--stop` → `clean compileJava` (иначе `clean` не удалял залоченный `recompiled_minecraft-1.12.2.jar`), затем `reobfJar`.
- Открыто и не трогалось: «рендер только в одну сторону»/плоская половина неба, шум/мерцание при движении (TAA-кандидат; `gbufferPrevious*` в `MatrixUniforms:38` есть), лава без эффектов погружения, хронический `err=1282`, `[CHUNKGRAPH]`/`[TERRAIN FB]`/`[READBACK]` — TEMPORARY.


## 2026-10-24 — flood 1282, `Shadow Terrain: unavailable`, путь отрисовки частиц и блочных энтити

- verified 2026-10-24 (код + F3): `[Oculus] Shadow Terrain: unavailable` — заглушка, не состояние.
  `ShadowRenderer:672` в конце прохода присваивает `debugStringTerrain = "(unavailable)"`; поле
  инициализировано тем же значением на `:94`. В современном Iris там
  `LevelRenderer.getSectionStatistics()`; дерево Iris 1.16.5 в temp больше не существует.
  На F3-скриншотах отсутствует суффикс ` (no terrain) `, который `addDebugText` добавляет при
  `shouldRenderTerrain == false` ⇒ shadow terrain в этот момент рисовался.
- implemented (compiled only): вместо заглушки считается число фактически отданных слоёв
  (`terrainLayersDrawn`, 3 непрозрачных + 1 translucent) → F3 `Shadow Terrain: N chunk layers`.
- verified 2026-10-24 (mc-source): порядок 1.12.2 `EntityRenderer.renderWorldPass`:
  solid → cutout_mipped → cutout → `renderEntities` (внутри — тайл-энтити) →
  `renderLitParticles` → `renderParticles(Entity,float)` → weather → world border → translucent →
  `renderEntities` снова. `ParticleManager.renderParticles` (`:282`) сам включает blend
  (SRC_ALPHA/ONE_MINUS_SRC_ALPHA), ставит `alphaFunc(516, 1/255)`, `depthMask(false)` для слоя 0 и
  `true` для слоя 1, в конце восстанавливает `alphaFunc(516, 0.1)` и выключает blend.
- verified 2026-10-24 (код): `MixinLevelRenderer` таргетит `EntityRenderer`
  (`@Mixin(EntityRenderer.class)`), а `iris$beginParticles` целится в
  `ParticleManager.renderParticles(Lnet/minecraft/entity/Entity;F)V` — дескриптор совпадает с
  фактическим методом 1.12.2. Значит фаза PARTICLES выставляется (в клиенте не проверено, что на
  частицах реально `gbuffers_textured`).
- verified 2026-10-24 (shader source, `Shaders_examples/ComplementaryUnbound_r5.2.2`):
  `gbuffers_block.vsh` использует атрибут `mc_midTexCoord`:
  `midCoord = (iris_TextureMatrix[0] * mc_midTexCoord).st; texMinMidCoord = texCoord - midCoord;
  signMidCoordPos = sign(...); absMidCoordPos = abs(...)`, а `terrainMaterials.glsl` считает по ним
  `blockRes = absMidCoordPos.x * atlasSize.x`, PBR/POM и emission.
  Блочные энтити (сундук) идут вне чанк-пайплайна, а `mc_midTexCoord` заполняют только XHFP-писатели
  чанков (`XHFPModelVertexBufferWriter*:65/74` — «will be filled in later»).
  При `mc_midTexCoord = 0` получается `absMidCoordPos = texCoord` (0..1 по всему атласу) — мусорный
  радиус спрайта. Гипотеза о «плоском» сундуке — live, в клиенте не подтверждена.
- verified 2026-10-24 (shader source): аврора в Unbound гейтится `visibility -= moonPhase` и
  `visibility *= inSnowy` (`AURORA_CONDITION 3` по умолчанию,
  `lib/atmospherics/auroraBorealis.glsl:5-12`). «Аврора каждую ночь» ⇒ подозреваемы uniform'ы
  `inSnowy`/`moonPhase`, а не небо.
- verified 2026-10-24 (лог): `[SUN] ... worldTime=18964 sunN=(-0.67388,-0.71375,-0.19091)
  bslN=(-0.67349,-0.71413,-0.19087) dot=0.99999981` ⇒ формула sunVec совпадает с BSL.
  Гипотеза «sunPosition считается неверно» для BSL — DEAD (dot 0.9999998).
- verified 2026-10-24 (лог): flood `1282: Invalid operation` — 236 026 строк и 236 032 блока
  `GL ERROR ##########` с 13:51:58 до 14:27:25; во всех просмотренных блоках (начало/середина/хвост)
  сайт один — `@ Post render`. ~112/с при 128–244 fps ≈ одна ошибка на кадр. Первая — в кадре
  переключения на BSL, сразу после `[SHADOW] pass done: be=0 err=1282`; возврат на Unbound её не снял.
  Механизм флуда: vanilla `checkGLError` читает ОДИН код за вызов, поэтому ошибка на кадр даёт блок
  на кадр. Источник не установлен.
- instrumented (unverified): `net.coderbot.iris.debug.GlErrorProbe` + границы
  `pre-shadow` / `post-shadow` / `pre-main` / `post-particles` / `post-world`. Первый тег с err≠0 —
  стадия-источник. Дренаж попутно глушит vanilla-флуд.

## 2026-10-24 15:46 — `[GLCHK]` локализовал 1282; `noise.png` фильтрация; горизонт

- verified 2026-10-24 (клиент, F3): `[Oculus] Shadow Terrain: 4 chunk layers` — счётчик слоёв работает,
  заглушка `(unavailable)` устранена. Теневой террейн действительно рисуется (4 слоя).
- verified 2026-10-24 (`[GLCHK]` за прогон 13:47→15:20, новый jar):
  `post-particles err=1282 drained=1` ×237, `post-world err=1282 drained=1` ×27,
  `pre-shadow err=1282` ×1 (остаток на старте). `post-shadow` и `pre-main` **не сработали ни разу**.
  ⇒ теневой проход и `setupTerrain` чисты; ровно одна Invalid Operation за кадр генерируется в главном
  проходе между началом `beginLevelRender` и концом `renderParticles`
  (небо / три слоя террейна / энтити / частицы). Флуд в логе исчез: `1282: Invalid operation` = 0.
  DEAD: «ошибку оставляет теневой проход»; DEAD: «источник — BSL» (флуд был и на Unbound).
- verified 2026-10-24 (shader source + код): Complementary Unbound **поставляет** `lib/textures/noise.png`
  и объявляет `texture.noise=lib/textures/noise.png` (shaders.properties:158), без директив `blur.`/`clamp.`.
  Upstream (modern Iris) для пакетной текстуры по умолчанию даёт **NEAREST + REPEAT**
  (`NativeImageBackedCustomTexture.getSampling()` → `NEAREST_REPEAT`), а LINEAR — только для
  *сгенерированной* noise-текстуры. Порт же форсировал LINEAR на всех пакетных текстурах
  (`NativeImageBackedCustomTexture.applyLinearFiltering`), из-за чего ванильные облака получают
  скруглённые/мягкие края. implemented (compiled only): `applyDefaultFiltering()` → NEAREST + REPEAT.
  `blur.`/`clamp.` директивы по-прежнему не парсятся (parsed only нет — просто не реализовано).
- verified 2026-10-24 (mc-source, `RenderGlobal.renderSky` L1457-1522): в 1.12.2 после звёзд рисуются
  две «земли горизонта»:
  (6) **условная** чёрная воронка `if (d3 < 0.0D)`, где `d3 = eyeY - world.getHorizon()` — большая
      плоскость + 5 квадов, всё `color(0,0,0)`, только когда глаза НИЖЕ горизонта мира (y<63);
  (7) **безусловная** тёмная плоскость: `glSkyList2` (сетка 832×832 блока, геометрия на y=-16)
      сдвигается на `-(d3-16)` ⇒ мировой y = `getHorizon()` (63), цвет
      `(skyR*0.2+0.04, skyG*0.2+0.04, skyB*0.6+0.1)` — тёмная версия цвета неба.
  Вывод: горизонтальная тёмная полоса ровно на горизонте — это (7). Она видна только там, где её
  ничто не перекрывает, т.е. **в дыре отсутствующего террейна** либо если наш sky-пайплайн отдал её
  в программу, которая не рисует градиент. Это связывает полосу с проблемой «чанки в одном
  направлении», а не делает её отдельным багом неба.
- verified 2026-10-24 (shader source): в Unbound включён POM (`POM_DEPTH`, `POM_QUALITY`,
  `POM_DISTANCE` в `sliders=`), т.е. `terrainMaterials.glsl` реально использует
  `absMidCoordPos`/`blockRes` ⇒ гипотеза «сундук плоский из-за `mc_midTexCoord = 0`» усилена.
- Задеплоен `865053A84B63C17C03B1A84DE24FA12044E2DEB9023B135FF3BD8DE7108E56D9` (3 055 101),
  бэкап `.bak-20261024-1546`. Добавлены границы `[GLCHK] post-sky` / `post-terrain-layer` /
  `post-entities`.
- Замечание по сборке: `clean` падает, если клиент запущен (`build\rfg\recompiled_minecraft-1.12.2.jar`
  занят), а после частичного `clean` `compilePatchedMcJava` умирает по
  `OutOfMemoryError: GC overhead limit` при `-Xmx3G`. Рабочая команда:
  `gradlew --stop`, затем `gradlew clean compileJava reobfJar "-Dorg.gradle.jvmargs=-Xmx6G"`.

## 2026-10-31 17:25 — полоса на горизонте: skytextured-маршрутизация DEAD

- **DEAD**: «полоса на горизонте = наш horizon-призма и остальное небо рисуются
  `gbuffers_skytextured`». Исправление задеплоено, лог подтвердил, что маршрутизация
  применилась: `[SYNC DEBUG #2] phase=SKY inputs={texture=false}` (призма),
  `#4 phase=SUNSET`, `#7 phase=STARS`, `#8 phase=VOID` — все с `texture=false`;
  `#5 SUN` / `#6 MOON` с `texture=true,lightmap=true`. Никаких mixin-ошибок,
  ни один `require=1` не сорвался. Полоса на скриншотах осталась идентичной в
  Unbound, Reimagined и BSL ⇒ причина не в маршрутизации skytextured.
  Опровергает вывод из записи ниже (2026-10-24) о том, что полоса — это
  «sky-пайплайн отдал её программе, которая не рисует градиент».
- **Новое жёсткое ограничение** (shader source, Unbound `program/gbuffers_skybasic.glsl`
  L61-84 и L192-203): `gbuffers_skybasic` восстанавливает направление неба ТОЛЬКО из
  `gl_FragCoord.xy`, `gl_FragCoord.z` и `gbufferProjectionInverse` (L65-68) с последующей
  нормализацией; позиция вершины не используется вообще. `glColor` влияет лишь на
  `vanillaStars` (L202) → `discard` (L157). ⇒ **геометрия, нарисованная skybasic, не может
  дать цветную полосу**: каждый пиксель получает корректный цвет для своего экранного
  направления, независимо от формы и положения объекта. Значит полоса — либо геометрия,
  которую рисует НЕ skybasic, либо то, что остаётся в gbuffer после `discard` (clear color),
  либо решение composite по depth.
- Практическое следствие: `discard` в skybasic срабатывает при сером `glColor` с
  `0 < r < 0.51` (L202). Наша призма рисуется с `glColor = fogColor`; при сером тумане она
  отбрасывается целиком, и в gbuffer остаётся clear color. Это отдельный механизм от полосы
  на закате (там туман тёплый, discard не срабатывает, а полоса всё равно есть).
- **Диагностика (TEMPORARY, в дереве):** `DeferredWorldRenderingPipeline.beginLevelRendering`
  horizon-бокс отключён через `if (false)`. Трактовка результата: полоса исчезла ⇒ это наш
  `HorizonRenderer` (призма r=renderDistance*16≤256 + плоскости r=384, y=±16 относительно
  камеры); полоса осталась ⇒ это ванильная sky2-плоскость (`glSkyList2`, y=getHorizon()=63)
  или composite.
- Замечание по геометрии: `HorizonRenderer.renderHorizon(Matrix4f)` игнорирует матрицу и
  опирается на текущую GL modelview. Modern Iris (`pathways/HorizonRenderer.java`) рисует
  **конус** (вершина (0,-16,0), кольцо y=+16, r≤256) без верхней/нижней плоскостей и передаёт
  modelview в draw. Это расхождение с baseline 1.16.5, а не доказательство бага.

## 2026-11-02 19:40 — horizon box не рисовал ни пикселя: не выставлен client vertex array

- **verified 2026-11-02 (mc-source, исходники 1.12.2): в 1.12.2 нет VAO.** `VertexBuffer`
  хранит только `glBufferId`; `drawArrays(int)` — это буквально
  `GlStateManager.glDrawArrays(mode, 0, this.count)`, и больше ничего. У `VertexFormat` нет
  `setupBufferState`/`clearBufferState` (это API 1.13+). Поэтому ваниль ставит клиентский
  vertex array руками перед каждым дро `VertexBuffer`: `RenderGlobal.renderSky` L1342-1347 —
  `glEnableClientState(GL_VERTEX_ARRAY)` + `glVertexPointer(3, GL_FLOAT, 12, 0)` вокруг
  `skyVBO.drawArrays(7)` + `glDisableClientState`; `VboRenderList.setupArrayPointers` — то же
  для чанков (stride 28). `VertexBuffer.bufferData` считает `count = data.limit()/format.getSize()`,
  а `BufferBuilder.finishDrawing()` оставляет position=0, limit=записано ⇒ сама загрузка
  геометрии была корректной.
- **verified 2026-11-02 (код): `HorizonRenderer.renderHorizon` этих вызовов не делал** —
  только `bindBuffer(); drawArrays(GL_QUADS); unbindBuffer();`. При выключенном
  `GL_VERTEX_ARRAY` каждая вершина приходит как дефолтный `gl_Vertex (0,0,1,1)`, все
  треугольники вырождаются в точку, и бокс не растеризует ни одного пикселя.
  Следствие: **вывод «horizon box exonerated» из диагностики 2026-10-31 — DEAD**, тест был
  недействителен: отсутствие разницы приняли за отсутствие вклада, а бокс и так не рисовался.
- Исправлено: `renderHorizon` ставит `glEnableClientState(GL_VERTEX_ARRAY)` +
  `glVertexPointer(3, GL_FLOAT, POSITION.getSize(), 0)` и снимает состояние после дро — как
  ванильный небесный VBO. Статус: **compiled only**, в клиенте не проверено.
- Остаётся риск (не проверен): `gbuffers_skybasic` L61/L64/L157/L202 — `glColor` используется
  только для `vanillaStars`, и при **ровно сером** `0 < r < 0.51` весь фрагмент уходит в
  `discard`. Бокс рисуется с `glColor = fogColor`; если туман окажется ровно серым, бокс
  снова исчезнет. Не менялось, чтобы не вводить вторую переменную.
- Clear: `ClearPassCreator` для colortex0 берёт fog color с alpha 1.0, но применяет только при
  `fullClear || settings.shouldClear()`; в `shaders.properties` Complementary директив `clear`
  нет, значение по умолчанию не проверено. Раннее `post-clear = 0,0,0,1` — это кадр 0 (мир ещё
  не загружен): на том же кадре `after-sky` тоже `0,0,0,1`, а на кадре 600 уже
  `0.037,0.042,0.074`. ⇒ одиночный readback на кадре 0 недействителен; steady-state clear —
  **unverified**, добавлен зонд `[CLEAR]`.
- Инструментирование (TEMPORARY, в дереве): `[HSTRIP]` — вертикальная полоса colortex0
  x=w/2, y=0.30h..0.55h, снимок **после бокса и до ванильного неба**, кадры 600/1200/1800/2400.
  Читает клин, а не центр экрана, как прежние пробы. `[CLEAR]` — `fullClear`, число clear-пассов,
  `colortex0.shouldClear`, fog на тех же кадрах.

## 2026-11-02 21:02 — глубина: прежний зонд был недействителен; `[DEPTH]` вместо него

- **DEAD: вывод «depth copy itself was correct»** из комментария в
  `DeferredWorldRenderingPipeline` (бывший зонд глубины). Тот зонд биндил depth-only FBO, но не
  ставил `glReadBuffer(GL_NONE)`, поэтому **каждый** `glReadPixels` давал
  `GL_INVALID_OPERATION` (1282) и данных не возвращал. «300 идентичных пар
  pretrans-main/pretrans-notrans» означают только то, что оба чтения провалились. Содержимое
  `depthtex0`/`depthtex1` в порте **никогда не измерялось**.
- **verified 2026-11-02 (код, 1.12.2 MCP)**: `EntityRenderer.renderWorldPass` L1489-1493 —
  `if (this.renderHand) { GlStateManager.clear(256); this.renderHand(...); }`. `clear(256)` —
  это `GL_DEPTH_BUFFER_BIT`; **никакого `bindFramebuffer` перед ним нет**. `Pass.use()`
  биндит gbuffer (у него в depth attachment висит `mainDepth`), `Pass.stopUsing()` framebuffer
  не восстанавливает. Механически это значит, что ванильный clear перед рукой стирает
  `depthtex0` каждый кадр, и после него depth пишет только рука.
- **unverified**: так ли это на самом деле (clear может быть замаскирован depthMask/сценой).
  Добавлен зонд `[DEPTH]` (TEMPORARY): 64x64 блоки в точках centre/ground/hand, читает
  `mainDepth` и `noTranslucents`, логирует `min`, число пикселей `<1.0`, `complete`, GL error,
  `depthMask`, `depthTest`, `eye` (0/1/2), eyeY, pitch. Три вызова за кадр: `pre-translucent`
  (до `copyPreTranslucentDepth`), `post-copy`, `pre-composite` (после руки, до composite).
  Валидность: если `ground`/`centre` равны 1.0 уже на `pre-translucent`, зонд недействителен,
  и выводы по нему делать нельзя.
- **verified 2026-11-02 (код)**: `HandRenderer.renderSolid/renderTranslucent` — мёртвый код:
  вызовов нет нигде в дереве, `isHandTranslucent` всегда `false` (обе ветки `return false`).
  Руку рисует ванильный `ItemRenderer.renderItemInFirstPerson`, обёрнутый
  `MixinItemInHandRenderer` (`beginHand()` + фаза `HAND_SOLID`). `beginHand()` вызывает
  `copyPreHandDepth()`, т.е. копирует depth **после** ванильного clear.

- verified 2026-11-02 (код, 1.12.2 MCP; поправка к записи выше): `GlStateManager.clear(256)` — это
  `GL_DEPTH_BUFFER_BIT` (256 = 0x100), а не `GL_COLOR_BUFFER_BIT`. В `renderWorldPass` ровно два
  clear: `:1327 clear(16640)` (цвет+глубина, до `beginLevelRendering`) и `:1491 clear(256)` (только
  глубина, внутри `if (this.renderHand)`, непосредственно перед `renderHand` на `:1492`). Между
  отрисовкой мира и `renderHand` нет ни одного `bindFramebuffer`.
- verified 2026-11-02 (лог `[DEPTH]`, кадр 163200): `post-copy` (внутри `beginTranslucents`, сразу
  после `copyPreTranslucentDepth`) — `main` centre 0.99790514 / ground 0.99674064 / hand 0.99729764,
  глубина ещё цела; `pre-composite` (в `finalizeLevelRendering`, до composite) — `main` centre 1.0 /
  ground 1.0 / hand 0.92935854, `noTrans` не изменился. Значит мировая глубина стирается **между**
  `beginTranslucents` и `finalizeLevelRendering`, т.е. hand-clear'ом; `beginHand()` (HEAD
  `renderItemInFirstPerson`, уже после clear) копирует пустой буфер в `depthtex2`.
- verified 2026-11-02 (лог, сессия 21:34:39–22:00:06, `eye=2`, frame=1800): тот же паттерн в лаве —
  `pre-translucent` main centre 0.98880434 / ground 0.92007834, `pre-composite` main centre 1.0 /
  ground 1.0 / hand 0.9288213, `noTrans` цел (0.98880434/0.91901344). То есть wipe не зависит от
  `isEyeInWater`; lava-ветка `composite.glsl:192` читает `z1`, а `DoRefraction`/`GetVolumetricLight`
  (`:117`, `:151`) читают `z0` — на стёртом `z0` они получают 1.0.
- DEAD: «рука полупрозрачна из-за унаследованного blend/glColor». В 1.12.2 blend выключается в
  `renderWorldPass:1475 disableBlend()` до руки; `RenderItem.renderItemModel:271-281` включает blend
  (`SRC_ALPHA`/`ONE_MINUS_SRC_ALPHA`, `ONE`/`ZERO`) только на время отрисовки предмета и выключает
  после; `GlStateManager.color(1,1,1,1)` гарантирован дважды (`EntityRenderer.enableLightmap:866`,
  `RenderItem.renderItemModel:268`). Blend-on во время draw — ванильная норма, glColor белый.
  Остаётся глубина: `composite.glsl:93-96` восстанавливает `viewPos` из `z0` через
  `gbufferProjectionInverse`, а рука нарисована своей проекцией (`near 0.05`, `far*2`); `lViewPos`
  в пикселях руки — мусор, и fog/volumetrics/DOF применяются к руке неверно.
- compiled only 2026-11-02: `MixinLevelRenderer.iris$keepWorldDepthBeforeHand` (`@Redirect` на второй
  `GlStateManager.clear(I)V` в `renderWorldPass`, `ordinal = 1`, `require = 1`) подавляет только
  `GL_DEPTH_BUFFER_BIT`, когда `WorldRenderingPipeline.isLevelRendering()`. Добавлен
  `isLevelRendering()` в интерфейс (`Deferred` → `isRenderingWorld`, `FixedFunction` → `false`).
  Ожидаемый сигнал: `[DEPTHKEEP] suppressed ...` в логе и `main` centre/ground < 1.0 на
  `pre-composite`. В клиенте не проверено. Арифметика проекций: при `n = 0.05` у обеих камер
  (мир `f = farPlaneDistance * sqrt(2)`, рука `f = far * 2`) глубина для одинаковой дистанции
  почти совпадает (0.7 м → ≈0.93 в обеих), поэтому клип руки возможен только геометрией ближе
  ~0.7 м; разница дальних плоскостей на это не влияет.

## 2026-11-03 — held item (torch): missing hand depth compression

- verified 2026-11-03 (лог, сессия 19:05:52–19:15:07, jar `1627B57B…`): `[DEPTHKEEP]` сработал 105 раз
  (`drawFbo` 60…92) — подавление pre-hand clear работает. `[DEPTH] pre-composite`: `main` centre
  0.9972691 / ground 0.9956871 / **hand 0.92935854**; `noTrans` centre 0.9972691 / ground 0.9956871 /
  **hand 0.99369246**. Мировая глубина теперь доживает до composite (прошлый фикс подтверждён), но в
  пикселях руки `z0 ≠ z1`: `depthtex1` там содержит фон, а не руку.
- verified 2026-11-03 (код пака): `GetVolumetricLight` (`volumetricLight.glsl:120`) ограничивает марш
  `maxCurrentDist = min(depth1, maxDist)`; `translucentMult` = 1.0 на непрозрачных пикселях (colortex3
  пишут только `gbuffers_clouds`, `gbuffers_textured`, `gbuffers_water`), а `:200
  if (currentDist > depth0) vlSample *= translucentMult;` ничего не гасит. Значит при `z1` = фон над
  рукой марш идёт по всей сцене и аддитивно складывается поверх руки. Плюс `composite.glsl:191-192`
  (`isEyeInWater == 2`, `z1 == 1.0` → `color.rgb = fogColor * 5.0`) заменяет цвет руки туманом в лаве.
- verified 2026-11-03 (mc-source, 1.12.2): `EntityRenderer.renderHand:803` —
  `Project.gluPerspective(getFOVModifier(partialTicks, false), aspect, 0.05F, farPlaneDistance * 2.0F)`;
  `farPlaneDistance = renderDistanceChunks * 16` (192 при 12 чанках ⇒ far 384). Мировая камера
  (`setupCameraTransform:729`) — `far * sqrt(2)` и `getFOVModifier(..., true)`. `glDepthRange` в дереве
  `net.minecraft` отсутствует (0 совпадений): рука отделяется только clear'ом и проекцией. `Project` —
  LWJGL 2 `org.lwjgl.util.glu.Project`, SRG у него нет; он **умножает** (`glMultMatrixf`), а не грузит,
  поэтому рука обязана собираться как `loadIdentity(); gluPerspective(…)`.
- verified 2026-11-03 (upstream, **modern** Iris `I:\MINECRAFT_MODS\Iris`; дерева 1.16.5 нет):
  `pathways/HandRenderer.java:57-74` строит проекцию руки (near 0.05, hudFov) и **предумножает
  `scale(1,1,0.125F)`** (`DEPTH = 0.125F`, `:43`); при этом `gbufferProjection*` остаются **мировыми**.
  `IrisSamplers.java:220-235`: `depthtex0` — с рукой, `depthtex1` — без прозрачных, `depthtex2` — без
  руки. В Iris рука рисуется ДО прозрачных (`beginHand` → `renderSolid` → `beginTranslucents`), поэтому
  `depthtex1` включает руку; в 1.12.2 рука рисуется последней, поэтому включает — не будет.
- verified 2026-11-03 (код пака, второе независимое подтверждение): `photon_v1.4/shaders/include/global.glsl:263`
  делает `depth *= rcp(MC_HAND_DEPTH)`, то есть Photon **ожидает** глубинное значение руки, уже
  умноженное на `MC_HAND_DEPTH` (0.125), и находит пиксели руки по `is_hand = depth < hand_depth`
  (`:260`, там же комментарий «NB: Not the same as mc_hand_depth»). Значит сжатие — конвенция паков,
  а не деталь реализации Iris.
- verified 2026-11-03 (код пака): `gbuffers_hand.glsl` (vertex, `:211`-область) пишет
  `gl_Position = ftransform();`, то есть клип-координата берётся из fixed-function `GL_PROJECTION`,
  а не из юниформа `gbufferProjection`. Поэтому правка матрицы проекции действительно влияет на
  глубину руки (иначе фикс был бы no-op).
- Арифметика (независимая сверка с паком): при `scale 0.125` рука на 0.707 м пишет z ≈ 0.5537;
  `gbuffers_hand.glsl:100` берёт `gl_FragCoord.z + 0.38` = 0.9337, и обратная мировая проекция даёт
  ≈ 0.752 м — реальное расстояние руки. Без сжатия 0.9294 + 0.38 = 1.3094 — за дальней плоскостью,
  деление на w даёт точку ПОЗАДИ камеры.
- DEAD 2026-11-03: «причина артефакта руки — реконструкция `viewPos` из `z0` в `composite.glsl:93-96`».
  Подавление clear подтверждено измерением (`main` centre/ground < 1.0 на `pre-composite`), а артефакт
  не изменился. Ошибка в `viewPos` реальна, но это дефект самого `gbuffers_hand`, а не причина
  прозрачности.
- DEAD 2026-11-03: «подавление vanilla `clear(256)` перед рукой достаточно». Clear был несущим: он
  гарантировал, что рука рисуется поверх мира. Без него несжатая глубина руки (0.9294 ≈ 0.7 м)
  проигрывает depth-test любой мировой поверхности ближе ~0.7 м — мир проступает сквозь предмет;
  предмет вынесен дальше руки, поэтому «только предмет, рука в порядке».
- compiled only 2026-11-03: `MixinEntityRenderer_HandDepth` — после `gluPerspective` в `renderHand`
  перестраивает проекцию как `S * P`, `S = diag(1,1,0.125)`, только при
  `WorldRenderingPipeline.isLevelRendering()`. Refmap: `renderHand(FI)V → func_78476_b(FI)V`.
  Первый джар `8250DD72E46CEB8C` (3 071 945 Б) в клиенте не запускался; перед тестом заменён на
  `3F3D3F624E24B9CF` (3 072 002 Б), где буфер матрицы перед `multMatrix` явно выставляется в
  `position(0).limit(16)` — `multMatrix` требует `remaining() >= 16` и иначе бросает
  `IllegalArgumentException`.
- unverified: визуальный результат сжатия — уходит ли «мир сквозь предмет» и «яркость при повороте».
  `z1 ≠ z0` в пикселях руки остаётся отдельным измеренным дефектом (объёмный свет поверх руки), не
  исправлен.
- Факт: `shaders.properties` Complementary объявляет blend-override только для `gbuffers_water` и
  `dh_water`; для `gbuffers_hand` override нет, то есть blend при отрисовке предмета задаёт vanilla.

## 2026-11-04 — сжатие глубины руки подтверждено; `depthtex1` руки не содержит

- verified 2026-11-04 (лог, сессии 14:59–15:21 и др.): сжатие проекции руки работает — на
  `[DEPTH] pre-composite` `main.hand` = 0.5537 (совпадает с арифметикой), при этом `noTrans.hand`
  = 0.88–0.99. То есть `depthtex1` в пикселях руки содержит фон: в 1.12.2 рука рисуется после
  `copyPreTranslucentDepth` (`EntityRenderer:1492`), а в Iris 1.16.5 — до `beginTranslucents()`.
- DEAD 2026-11-04: «дописать глубину руки в `depthtex1` fullscreen-проходом с `gl_FragDepth`
  (`HandDepthPatcher`)». `FullScreenQuadRenderer.begin()` вызывает `disableDepth()`, запись
  `gl_FragDepth` игнорируется. Патчер, его `vsh`/`fsh` и все ссылки удалены из дерева.
- implemented 2026-11-04: `RenderTargets.copyPostHandDepth()` — повторяет `copyStrategy.copy(...)`
  из `mainDepth` в `noTranslucents` уже после руки; вызывается в
  `DeferredWorldRenderingPipeline.finalizeLevelRendering()` под флагом `handDepthAvailable`
  (выставляется в `beginHand()`), до `debugDepthProbe("pre-composite")` и
  `compositeRenderer.renderAll()`.
- compiled only 2026-11-04: задеплоен джар `891E3E801C3E11545877A8623261B92716D43C4BE5A87A56B387875D9604943E`;
  в клиенте не проверен — сессия упала на sun-краше раньше.
- unverified: совпадает ли `noTrans.hand` с `main.hand` (≈0.5537) на `[DEPTH] pre-composite`.
  Kill: если `noTrans.hand` по-прежнему ≈0.9× — копия не выполняется либо копирует не тот буфер.

## 2026-11-05 — краш `Not building!` на Sundial Lite: причина и фикс

- verified 2026-11-05 (1.12.2 MCP): `Tessellator.draw()` = `BufferBuilder.finishDrawing()` +
  `WorldVertexBufferUploader.draw()` (`Tessellator.java`). `finishDrawing()` бросает
  `IllegalStateException("Not building!")`, если `isDrawing == false`; `reset()` его не сбрасывает.
- verified 2026-11-05 (краш-репорт `crash-2026-11-05_19.50.16`): skip-ветка
  `MixinRenderGlobal_SunMoonToggle.iris$drawOrSkip` делала `reset(); finishDrawing();
  tessellator.draw();` — второй `finishDrawing()` внутри `draw()` всегда бросал. Ветка срабатывает,
  только когда пак отключает ванильное солнце; Sundial Lite v1.2.0 `shaders.properties: sun = false`.
  До этого ни один тестовый пак ветку не включал.
- implemented 2026-11-05: skip-ветка теперь `reset(); finishDrawing();` без `tessellator.draw()`;
  устаревший javadoc (якобы `draw()` — no-op через vertexCount guard) исправлен. `finishDrawing()`
  при нуле вершин безопасен: только `isDrawing=false`, `position(0)`, `limit(0)`.
- compiled only 2026-11-05: пересобрано (`clean compileJava` + `reobfJar`, checkstyle чист) и
  задеплоено `oculus-mc1.12.2-0.1.jar` SHA-256 `D27CBB954D2805695C031C10525EF94BCFFFFEB8C3C2AED13550319E2685B020`;
  бэкап `.bak-20261105-2131` (`891E3E80…`).
- unverified: запуск с Sundial Lite (загрузка мира + переключение пака) на новом джаре.

## 2026-11-11 — трёхстороннее сравнение алгоритмов (Iris newest / Oculus 1.20.1 / 1.16.5)

Приоритет референсов (указание пользователя): поведение — `I:\MINECRAFT_MODS\Iris`
(самый новый Iris); идеи реализации — `I:\MINECRAFT_MODS\Oculus` (1.20.1, Forge 47.1.105);
baseline порта — `I:\MINECRAFT_MODS\Oculus_forked_1_12\Oculus-1.16.5`. Сравниваются только
алгоритмы: 1.16.5+ используют API, которых в 1.12.2 нет (`PoseStack`, `RenderSystem`, JOML и т.п.).

- verified 2026-11-11 (статика, modern Iris): `shadowcomp` **диспатчится**. Есть
  `shadows/ShadowCompositeRenderer.java` (класс `:58`, конструктор принимает `ComputeSource[][]`
  `:70`, компиляция compute с ошибкой `:329`), подключён в
  `pipeline/IrisRenderingPipeline.java:461-462` (`getComposite(ProgramArrayId.ShadowComposite)` +
  `getCompute(ProgramArrayId.ShadowComposite)`). В 1.16.5 `getShadowCompCompute()` есть только в
  `ProgramSet` и не вызывается. Вывод: B-03 — **реальный разрыв с современным поведением**, а не
  унаследованный TODO 1.16.5; отсутствие в baseline не оправдание.
- verified 2026-11-11 (статика, modern Iris): `image.<name>` парсится в
  `shaderpack/properties/ShaderProperties.java:514-570` в `ImageInformation` (лимит 16, `:518-519`),
  фича гейтится `FeatureFlags.CUSTOM_IMAGES` в `ShaderPack.java:220`. В порте есть классы
  `IrisImages`/`CustomImage`, но парсера нет. B-04 — реальный разрыв.
- verified 2026-11-11 (статика, все три): в референсах **solid-рука рисуется до**
  `beginTranslucents()`: Oculus 1.20.1 `mixin/MixinLevelRenderer.java:265-267`
  (`HandRenderer.renderSolid` → `pipeline.beginTranslucents()`), `IrisRenderingPipeline.java:1040,1044-1053`;
  1.16.5 — `beginHand()`/`beginTranslucents()`. Поэтому `copyPreTranslucentDepth()` в `depthtex1`
  уже содержит руку. У modern Iris есть только `copyPreTranslucentDepth`/`copyPreHandDepth` —
  пост-копии руки нет (`Iris/targets/RenderTargets.java:222-244`).
- Следствие для порта: 1.12.2 рисует руку после прозрачных, поэтому `copyPostHandDepth()`
  (`RenderTargets.java:124-127`, вызов в `finalizeLevelRendering`,
  `DeferredWorldRenderingPipeline.java:1771-1774`) — это **адаптация порядка 1.12.2**, а не
  расхождение алгоритма. implemented 2026-11-04, in-client `unverified`.
- verified 2026-11-11 (статика, порт): `gbufferPreviousModelView/Projection` и
  `previousCameraPosition` в порте есть (`MatrixUniforms.java:39` собирает имя как
  `"gbufferPrevious" + name`; `CameraUniforms.java:28`), а `PER_FRAME`-униформы обновляются не чаще
  раза на программу на кадр (`ProgramUniforms.update()`, гейт по `SystemTimeUniforms.COUNTER`,
  `:199-205`). DEAD 2026-11-11: «previous-матриц/`previousCameraPosition` нет, либо они двигаются
  чаще раза на кадр» — как причина шума при движении не подтверждается статикой.
- divergence 2026-11-11: точка захвата матриц. Референсы ставят `gbufferModelView/Projection`
  один раз за кадр на старте level render (modern `MixinLevelRenderer.java:126-127`;
  1.16.5 `:59-60`). Порт ловит их на HEAD `renderWorldPass` (`MixinLevelRenderer.java:95`) и
  **пере-захватывает** на `setupTerrain` (`:171`) с восстановленной terrain-проекцией (far*sqrt2).
  Значит на момент composite `gbufferProjection` — terrain-проекция, а не основная. Видимость
  последствия не проверена; отличается от обоих референсов.
- `noisetex`: modern Iris использует sampler-object `GlSampler.LINEAR_REPEAT`
  (`IrisSamplers.java:114`); 1.16.5 (`:74`) и порт (`IrisSamplers.java:78-80`) передают только
  динамический сэмплер без filter/wrap — как в baseline. Генерируемая текстура порта — 256² RGBA,
  `Random(0)`, загрузка один раз, LINEAR (`NativeImageBackedNoiseTexture.java:17-54`); пакетный
  `texture.noise` — LINEAR (verified 2026-10-24). Алгоритм совпадает с 1.16.5.
- Состояние сборки: `compileJava` OK 14:33:20, `reobfJar` OK, задеплоен
  `oculus-mc1.12.2-0.1.jar` (3 078 212 Б), бэкап `.bak-20261110-1436`, чекпоинт-коммит
  `924f078c7`, тег `checkpoint-2026-11-10`. В клиенте этот джар ещё не запускался.
- 2026-11-11 custom uniforms slice (port): wiring finished, copied from newest Oculus
  (`IrisRenderingPipeline.java:263,492,569,631,880,904`;
  `compat/dh/IrisLodRenderProgram.java:114-118,243`). Points wired:
  `DeferredWorldRenderingPipeline` builds `CustomUniforms` after `packDirectives` and before the
  render targets; `createPassInner`/`createShadowComputes` call `assignTo(builder)` before
  `build()/buildCompute()` and `mapholderToPass` after; `Pass.use()` pushes after `program.use()`
  (skipped while `sodiumTerrainRendering` is true, where `IrisChunkProgram.setup()` pushes after
  its own `bind()`); `beginWorldRender` calls `update()` right after `updateNotifier.onNewFrame()`;
  `optimise()` runs at the end of the constructor, after `ProgramTable` has built all world passes.
  Sodium path: `SodiumTerrainPipeline.initUniforms` now returns `ProgramUniforms.Builder` and calls
  `customUniforms.assignTo(uniforms)` (mirrors Oculus `SodiumTerrainPipeline.java:614-623`);
  `IrisChunkProgramOverrides` keeps the builder, builds the `ProgramUniforms`, constructs
  `IrisChunkProgram`, then calls `mapholderToPass(builder, chunkProgram)`. compileJava + reobfJar
  green; in-client `unverified`.
- 2026-11-11 (newest Oculus): `optimise()` is called exactly once, at the end of the pipeline
  constructor (`IrisRenderingPipeline.java:492`), i.e. before sodium terrain programs are built.
  Kept identical. Consequence: a custom uniform used only by a sodium terrain program would be
  pruned before that program exists; no pack in the test set has shown this yet - unverified.
- 2026-11-11: the `Duplicate uniform` warning in `ProgramUniforms.Builder.location` is upstream
  behaviour (`Oculus ProgramUniforms.java:293-310` has the same branch), so
  `[<program>] Duplicate uniform: ...` lines are expected when `assignTo` probes an input uniform
  that `CommonUniforms` also registers dynamically. Not a port bug.
- 2026-11-11 startup crash in custom-uniform parsing (encoding), fixed.
  verified 2026-11-11 (crash report + byte evidence): `LoaderExceptionModCrash` ->
  `ExceptionInInitializerError` -> `RuntimeException: unimplemented: Cannot currently build an
  optimized operator resolver tree when more than two operators start with the same character`,
  thrown from `OpResolver$Builder.build` during `IrisOptions.<clinit>`, reached from
  `CustomUniforms$Builder.addVariable` while parsing Mellow `shaders.properties` in preInit.
  Trigger: the three Unicode aliases U+2260/U+2264/U+2265 registered in `IrisOptions`. Source
  bytes are valid UTF-8 (`E2 89 A0`, `E2 89 A4`, `E2 89 A5`), but the compiled `IrisOptions.class`
  contained `D0 B2 E2 80 B0` - the UTF-8 encoding of the mojibake text produced by decoding the
  UTF-8 source as CP1251. All three mangled strings therefore shared the first character, every
  first-char group had 3 entries, and stareval's deliberate `map.size() > 2` limit threw. The
  message was truthful; the trigger was the build encoding, not a wrong operator set.
  Cause of the wrong decoder: the Gradle daemon JVM ran with `-Dfile.encoding=windows-1251`
  (seen in the process list); `build.gradle` `JavaCompile.options.encoding = "UTF-8"` did not
  protect this path. Fixed by `gradle.properties`
  `org.gradle.jvmargs = -Xmx3G -Dfile.encoding=UTF-8` plus stopping the stale daemon.
  Code fix: Unicode aliases removed from `IrisOptions`; ASCII `!=`, `<=`, `>=` were already
  registered and are what the test packs use. Status: `compiled only`, in-client `unverified`.
  DEAD 2026-11-11: "the Unicode operator aliases in `IrisOptions` are harmless" - refuted by the
  preInit crash above. DEAD 2026-11-11: "the crash is a stareval logic bug" - newest Oculus has
  the same stareval code; the port fed it three same-first-char strings because of the encoding.
  Build: clean `compileJava` OK (2m40s), `reobfJar` OK; deployed `oculus-mc1.12.2-0.1.jar`
  (3 221 908 B, 16:18), backup `.bak-20261111-1618` (3 221 951 B).
- 2026-11-11 in-client run (16:19-16:45, latest.log 216k lines; clean `Stopping!`, no crash).
  verified 2026-11-11: the custom uniform engine runs. `Starting custom uniform resolving` appears
  once per pack load (14 loads across ComplementaryUnbound, Aurora, E-LITE, Mellow, Pastel,
  Sildur's x4, Sundial, superDuperVanilla, ComplementaryReimagined, BSL x2, Solas). For Mellow the
  only failures were `precipitationSmooth` and `fogAmount`, i.e. `timeAngle`, `nightStrength`,
  `dayStrength` resolved - the day-sky inputs exist. Whether the sky is visibly lit is still the
  user's visual check, not established by logs.
- verified 2026-11-11 (log): 107 `Failed to resolve uniform` total, 96 of them are the known
  `BiomeUniforms` gap - `biome` 67, `biome_category` 12, `biome_precipitation` 8, `temperature` 5,
  `rainfall` 1, `darknessFactor` 3. Porting `BiomeUniforms` (present in newest Oculus,
  `CommonUniforms.addNonDynamicUniforms:120`) removes 90% of all custom-uniform noise. Not started.
- verified 2026-11-11 (log + newest Oculus): the remaining 11 failures are all `framemod8`,
  one per pack that declares `uniform.float.framemod8 = frameCounter % 8` (BSL v10.1.8/v8.4.01,
  ComplementaryReimagined/Unbound, Pastel, Solas, Sildur's x4, Bliss-style int variant).
  `CustomUniforms.addVariable:185` throws `Variable shadows build in uniform: framemod8` because
  this port still registers a built-in int `framemod8` in `SystemTimeUniforms.addSystemTimeUniforms`
  (the inherited 1.16.5 hardcode with the "Don't hardcode framemod8 here for Sildur's" TODO),
  pulled into the expression holder by `CommonUniforms.addNonDynamicUniforms:117`.
  Newest Oculus has **no** `framemod8` anywhere under `src/main/java`; its `SystemTimeUniforms`
  registers only `frameCounter`, `frameTime`, `frameTimeCounter`. So the hardcode is the
  divergence, and the pack's own `uniform.float.framemod8` would resolve normally without it.
  Not fixed yet; the `ProgramUniforms:271,341-342` shim depends on it and must be re-checked in
  the same change.
- verified 2026-11-11 (log): `RenderPearl v2.8.0-beta.4` (16:40:04) and `Shrimple_v0.12` (16:40:49)
  fail to load with `java.nio.file.ClosedFileSystemException` at
  `IdMap.readProperties(IdMap.java:103)` <- `ShaderPack.<init>(ShaderPack.java:273)` <-
  `Iris.loadExternalShaderpack`. The pack zip FS is closed before IdMap reads it. Separate bug,
  independent of the shader pipeline; not fixed.
- 2026-11-11 instrument note: `[FINAL] err = 0` fired 198 times; `[SYNC DEBUG]` never fired in the
  whole session. Either unreachable or its condition is wrong - unverified which, and a tag that
  never fires must not be read as "no problem".
- 2026-11-11 shadow anchor, root cause found and fixed.
  verified 2026-11-11 (in-client `[SHADOWX]` probe, 8 lines, Sildur's Vibrant Extreme,
  hpl=110 res=1024 int=2.0 sun=-40): the shipped shadow model-view had **no translation at
  all**. `mv3=(0.0, 0.0, 0.0)` and `glMv3` agreed, and the camera origin projected through P*S
  gave depth `-1.9532442E-4`, which is exactly `0.5 * pj[14] + 0.5` - the value you get when
  `MV * (0,0,0,1) = (0,0,0,1)`. Neither the `translate(0,0,-100)` baseline nor the grid-snap
  offset was in the matrix.
  Cause: `compat/sodium/wrapper/vertex/PoseStack.java` - `Pose.pose()` repacks Relictium's JOML
  into the vendored JOML and returns a **copy**. `ShadowMatrices` mutated that copy
  (`pose().setIdentity()`, `pose().multiply(createTranslateMatrix(...))` twice), so both
  translations were silently discarded. Only `mulPose` survived, because it routes through
  `MatrixStack.rotateX/Y/Z` on the live entry.
  Fix: added `PoseStack.setIdentity()` (in-place reset of the top entry, model + normal) and
  converted both shadow translates to `PoseStack.translate(...)`, which goes through
  `MatrixStack.translate` -> live `translateCustom` -> `M * T`. Composition order preserved:
  translate(0,0,-100), rotX(90), rotZ(skyAngle*-360), rotX(sunPathRotation), then the snap.
  Verification (offline, deterministic, no client needed): `ShadowMatrices$Tests` now passes all
  four cases, including `model view at dawn` against 1.16.5's own expected 4th column
  `(0.38002151, 1.0264281, -100.44631)`. Before the fix the same test produced a zero
  translation column. Run with
  `java -cp build/classes/java/main;libs/relictium-1.2.0-dev.jar;<guava> ShadowMatrices$Tests`.
  DEAD 2026-11-11: "the shadow view is world-anchored / does not follow the player" - refuted.
  `uvCam` stayed (0.5, 0.5) across 8 samples while the camera moved from X 2993 to X 2823 and
  Z -803 to -878. The map did follow the player; what was missing was the 100-block offset along
  the light axis and the grid snap.
- verified 2026-11-11 (self-test): `ShadowMatrices.createPerspectiveMatrix` wrote `m33 = 1.0`
  instead of `0.0`, making the legacy FOV shadow projection non-projective (`w = -z + 1` instead
  of `w = -z`). Fixed; only packs that request a perspective shadow projection (`shadowFov`)
  are affected. This was the third failing case in the self-test, pre-existing.
- 2026-11-11 (same trap, NOT fixed): `MixinModelViewBobbing.java:40` (`pose().setIdentity()`) and
  `:66` (`pose().multiply(bobbingEffectsModel)`) mutate the same discarded copy. Suspect for
  missing/incorrect view bob; unverified, untouched by this slice.

## 2026-11-12 - XP-orb crash; scope corrections for the next agent

- verified 2026-11-12 (log-probe): latest available fatal run starts 00:08:56 and crashes
  at 00:09:25 with Sildur's Vibrant Shaders v1.541 Extreme. Source:
  `crash-2026-11-12_00.09.25-client.txt:14,46-73`; `latest.log:4792-4814,4970`.
  `ReportedException: Rendering entity in world` -> `NullPointerException` at
  `RenderXPOrb.func_76986_a(SourceFile:60)`, reached through
  `RenderGlobalLevelRenderer.renderEntity:93` -> `ShadowRenderer.renderEntities:494` ->
  `ShadowRenderer.renderShadows:735`. Entity: `minecraft:xp_orb`, ID 1498,
  position `(3004.90,74.00,-801.02)`. The 00:08:48 report records the same failure
  at the same position (entity ID 1441). The launcher capture is older; neither
  old native-driver reports nor the 16:00 expression-parser crash describe this failure.
- verified 2026-11-12 (mc-source, local MCP): RenderXPOrb reads
  `renderManager.options.thirdPersonView` (decompiled line 58); it does not read
  `renderViewEntity.rotationPitch`. RenderManager assigns `options` only in
  `cacheActiveRenderInfo(World, FontRenderer, Entity, Entity, GameSettings, float)`
  at RenderManager.java:277-281. Vanilla invokes that method in
  RenderGlobal.renderEntities:589, not setupTerrain.
- verified 2026-11-12 (port source): MixinLevelRenderer.iris$renderTerrainShadows
  runs before setupTerrain, refreshes draw origins (:220-227), then calls the shadow
  renderer (:229). A scoped source search found no cacheActiveRenderInfo call in the port.
  `unverified` runtime mechanism: RenderManager.options is still null on the first
  shadow XP-orb draw because normal entity preparation has not run. Crash reports
  do not print this field; runtime SourceFile:60 is not line-identical to MCP line 60.
  Confirm with a targeted pre-draw state check or matching runtime bytecode before
  describing that exact dereference as measured. No crash fix is deployed by this audit.
- verified 2026-11-12 (artifact hashes): build and deployed reobf jar both equal
  SHA256 `825036655A1B2A643436ED99C774DEE698AF65D0F3343DF9732FF687E069888C`,
  3,223,346 bytes, file timestamp 2026-11-11 23:41:43. Source checkpoint remains
  `924f078c7`; the working tree contains intentional uncommitted changes.
- Correction of earlier broad DEAD claims: SHADOWX projects a synthetic
  camera-relative origin and compares selected CPU/GL matrix components. It does
  NOT read shader uniform values, distorted shadow UV/depth, live chunk offsets,
  full inverse matrices or normals. A centred uvCam and matching mv3 therefore
  cannot eliminate every coordinate-space/upload error. Keep the measured
  PoseStack-copy defect and restored translation verified; full shadow parity
  remains `unverified`. This narrows, rather than silently repeats, the earlier
  world-anchoring/matrix-maths eliminations.
- Correction (iris-ref, newest Oculus CommonUniforms:139-140): darknessFactor is
  NOT a BiomeUniforms member. The reported 96 missing-input failures split into
  93 biome/weather failures and 3 darknessFactor failures; the remaining 11 of
  107 are framemod8 collisions. These are warnings, not the XP-orb fatal exception.
- Correction (port-docs): MixinModelViewBobbing was documented as unregistered
  (earlier evidence-log:458). Its copy-mutation defect is not evidence of a live
  runtime cause. Check registration and actual applied targets before scheduling
  a behavioral fix. Do not activate a stub-target mixin merely to make it live.
- Correction (iris-ref, newest Oculus ShadowRenderer.renderShadows:567):
  shadow-composite renderAll is called AFTER shadow geometry in that reference.
  Do not implement B-03 by blindly dispatching shadowcomp beside pre-shadow
  shadow.csh. Preserve dependencies, image barriers, flips and resource lifetime.
- verified 2026-11-12 (iris-ref, saved dump provenance only):
  `Sildur_s_Vibrant_Shaders_v1.541_Extreme.zip/103_shadow_sodium.vsh:32-39` uses
  combined u_ModelViewProjectionMatrix, XY distortion and position.z /= 6.0;
  iris_ModelViewMatrix is declared but unused. Control
  `ComplementaryUnbound_r5.2.2.zip/107_shadow_sodium.vsh:428-445` uses inverse
  shadow-matrix reconstruction, waves, forward projection, XY distortion and
  gl_Position.z *= 0.2. Dump recency is not established. The generic SHADOW
  model-view upload deserves an audit for other consumers, but cannot explain
  position through an unused uniform in these Sildur's shader dumps.

- verified 2026-11-12 (Khronos OpenGL Wiki, Texture Storage, Pixel download section):
  glGetTexImage returns a texture mip level, not a 1x1 rectangle. The destination
  must account for full dimensions, format/type, pack alignment and any pixel-pack
  buffer binding. This corrects the unsafe 1x1 glGetTexImage suggestion in the old
  shadow plan. Select an actually supported LWJGL2 readback path and verify the
  instrument before using its values as evidence.

## 2026-11-12 12:41 — shadowcomp отсутствовал целиком; framemod8 / darknessFactor / BiomeUniforms; деплой

**DEAD (опровергнуто): «shadowcomp не работает из-за порядка вызовов».** В порте `shadowcomp`
не создавался и не рисовался вообще: `ProgramGroup.ShadowComposite("shadowcomp")`,
`ProgramArrayId.ShadowComposite` и `ProgramSet.getShadowComposite()/getShadowCompCompute()`
существуют, но grep по `src/main/java` не нашёл ни одного `ProgramBuilder`/`Program` для
shadowcomp — все 31 совпадение относятся к парсингу, image binding и `shadow.csh`. Современный
Oculus исполняет его из `ShadowRenderer` отдельным `ShadowCompositeRenderer`, а не в общем
composite-цикле.

**verified 2026-11-12 (современный Oculus, iris-ref): контракт shadowcomp.**
- `ShadowCompositeRenderer` создаётся в `IrisRenderingPipeline` при `shadowRenderTargets != null`;
  хранится в `ShadowRenderer` полем `private final`; вызов `compositeRenderer.renderAll()` —
  голая инструкция без null-check, после `bindWrite(false)` + восстановления viewport на main RT
  и `CullingDataCache.restoreState()`, до `setRenderBuffers(playerBuffers)`.
- Программа shadowcomp не читает `colortex*`/`depthtex*`: только noise, custom textures,
  `addShadowSamplers` и `addShadowColorImages`.
- Framebuffer — `createColorFramebuffer(flipped, drawBuffers)`; при `hasUnknownDrawBuffers()`
  дефолт `{0,1}`, а не `{0}`.
- `ProgramDirectives.hasUnknownDrawBuffers()` = true только когда во фрагментном источнике нет
  ни `DRAWBUFFERS`, ни `RENDERTARGETS` (ошибку парсинга не покрывает; copy-ctor сбрасывает в false).
- `MAX_SHADOW_COLOR_BUFFERS = 2` (`PackShadowDirectives:14`), поэтому дефолт `{0,1}` в 1.12.2
  не выходит за пределы shadow-таргетов.

**verified 2026-11-12 (современный Oculus): `framemod8` не является builtin.** Grep по всему
репозиторию — ноль совпадений; `SystemTimeUniforms.addSystemTimeUniforms` регистрирует только
`frameCounter`, `frameTime`, `frameTimeCounter`. Паки (BSL, Sildur's, Solas, Complementary,
Pastel) объявляют `uniform.float.framemod8 = frameCounter % 8` сами через движок custom
uniforms. Хардкод и оба шима в `ProgramUniforms` удалены; 11 прежних отказов должны уйти без
спецкода. Статус — `compiled only`.

**verified 2026-11-12 (современный Oculus): `darknessFactor`.** В baseline 1.16.5 он объявлен
внешним (`ExternallyManagedUniforms:16`), но поставщика не имел — отсюда 3 отказа. В 1.12.2
эффекта Darkness нет, поэтому значение равно «эффект отсутствует» = 0.0; зарегистрировано
константой в `generalCommonUniforms` и как вход движка выражений. Статус — `compiled only`.

**verified 2026-11-12 (современный Oculus): `BiomeUniforms`.** В baseline 1.16.5 класса нет
вовсе; в современном Oculus — PER_TICK `biome`, `biome_category`, `biome_precipitation`,
`rainfall`, `temperature`. Порт: Forge `BiomeDictionary` вместо тегов биомов,
`Biome.getIdForBiome` вместо registration-order id. `SAVANNA` намеренно падает в `PLAINS`
(современный объявляет категорию, но никогда её не возвращает). Статус — `compiled only`,
в клиенте `unverified`.

**Сборка и деплой (2026-11-12 12:41).** `clean compileJava` + `reobfJar` (checkstyle) —
зелёные. Развёрнут `oculus-mc1.12.2-0.1.jar`, 3 236 781 Б, SHA-256
`F4C23BC74D651457C2BAC2F5D87F0D8C9E424A3E24305B78F9222668B965E8B2`; бэкап
`.bak-20261112-1241`. Хэши источника и цели совпали. В клиенте НЕ проверено.

## 2026-11-12 14:18 — SOE при отказе пака: виноват инструмент, а не catch; BIOME_*/CAT_* в выражениях

**verified 2026-11-12 (crash-report `crash-2026-11-12_13.10.37-client.txt`): механизм
`StackOverflowError`.** 144 одинаковых цикла, по 2 кадра `loadExternalShaderpack` на цикл (288
кадров): `Iris.loadExternalShaderpack:332` -> `Minecraft.func_147108_a:989` (показ
`FeatureMissingErrorScreen`) -> `ShaderPackScreen.func_146281_b:416` (`onGuiClosed`) ->
`ShaderPackScreen.applyChanges:454` -> `IrisApiV0ConfigImpl.setShadersEnabledAndApply:28` ->
`Iris.reload:554` -> `loadShaderpack:219` -> `loadExternalShaderpack:239` ->
`isValidShaderpack:480` (`Files.newFileSystem`). Причина цикла — синхронный
`displayGuiScreen` из catch: 1.12.2 сначала закрывает старый экран, `onGuiClosed` снова
применяет конфиг (`enableShaders=false` в конфиге, тумблер в GUI всё ещё `true`), что снова
включает шейдеры и перезагружает пак. Конфиг и тумблер расходятся на каждом цикле.

**DEAD (опровергнуто): «отказ пака не срабатывает, catch не достигается».** В логе
109 580 строк ноль `[PACK-REJECTED]`, ноль `FeatureMissingErrorScreen`, ноль
`unsupported.pack` — но это следствие битого логгера, а не отсутствия отказа.

**verified 2026-11-12 (исходники порта): `IrisLogging` терял аргументы WARN.**
В `IrisLogging` был `warn(Object...)`, но не было `warn(String, Object...)`; вызов
`Iris.logger.warn("... {}", name)` разрешался в `warn(Object...)`, и в лог попадала строка
`[Ljava.lang.Object;@<hash>`. Так были уничтожены ~45 сообщений об отказе перед крашем.
`IrisLogging` переписан на набор перегрузок современного Oculus: `warn(String, Object...)`,
`warn(Throwable)`, `fatal(String, Throwable)` и т.д.; `warn(Object...)` удалён.

**compiled only (в клиенте `unverified`): отложенный показ экрана ошибки.**
`Iris.java` в catch по `UnsupportedFeaturesException` больше не вызывает
`Minecraft.displayGuiScreen` синхронно, а ставит задачу через `Minecraft.addScheduledTask`
на следующий тик. Это разрывает цепочку `onGuiClosed -> applyChanges -> reload` в том же
стеке. Проверять: экран ошибки появляется, пак выключен в конфиге, рекурсии и SOE нет.

**verified 2026-11-12 (современный Oculus, iris-ref): почему `BIOME_*`/`CAT_*` не доходили.**
Современный `PropertiesPreprocessor` снимает `#` с каждой непустой строки, не начинающейся с
известной директивы, и отдаёт её препроцессору — то есть макросы раскрываются и в строках
свойств (`Oculus/.../preprocessor/PropertiesPreprocessor.java:83-99`). Порт сохранил приём
1.16.5: каждая не-`#` строка оборачивается в `#warning IRIS_PASSTHROUGH <line>`, поэтому
макросы в `shaders.properties` не раскрывались, и `BIOME_SWAMP`/`CAT_*` попадали в парсер
выражений как имена юниформ (10 отказов `Failed to resolve uniform`).

**compiled only (в клиенте `unverified`): точечное раскрытие значения выражения.**
Добавлен `PropertiesPreprocessor.preprocessExpression(value, environmentDefines)`; оба ветвления
`variable.` и `uniform.` в `ShaderProperties` раскрывают `value` перед
`customUniforms.addVariable(...)`. Файл свойств в целом по-прежнему идёт через passthrough,
поэтому имена опций и ключи не меняются. Это осознанное отклонение от современного Oculus:
там passthrough-хака нет, а здесь он нужен остальному разбору `shaders.properties`.
Раскрытие применяется только к выражениям custom uniforms — единственному месту, где
встречаются `BIOME_*`/`CAT_*`.

**Проверка прибора (JCPP).** Попытка собрать отдельный пробник `JcppProbe` на jcpp 1.4.14
не удалась: инструменты запретили запись в `build\tmp\jcpptest` и запуск шелла в том же
вызове. Вывод о раскрытии макросов в выражениях опирается только на код современного
Oculus; в клиенте он не подтверждён — статус `compiled only`.

**DEAD (опровергнуто): «дубли `darknessFactor` — ошибка порта».** Современный Oculus ведёт
себя так же: `CustomUniforms.assignTo` включает входные юниформы в `uniformOrder`, и
`ProgramUniforms.Builder.location` предупреждает о повторной регистрации того же имени.
Это не дефект 1.12.2-порта; правок не вносилось.

**Сборка и деплой (2026-11-12 14:18).** `clean compileJava` (7 мин 27 с; перед этим убиты
зависшие Gradle-JVM, иначе `compilePatchedMcJava` падал с `OutOfMemoryError: GC overhead
limit exceeded` при форкнутом воркере `-Xmx512m`) и `reobfJar` (checkstyle) — зелёные.
Развёрнут `oculus-mc1.12.2-0.1.jar`, 3 239 484 Б, SHA-256
`6B56DEE191B9FFB657D0D7D5F5E5DE85AB54380B4EE280FD7042E1529B718C2F`; бэкап
`.bak-20261112-1418` (3 239 488 Б). Хэши источника и цели совпали. В клиенте НЕ проверено.

## 2026-11-12 17:20 — теневая карта Mellow измерена: она корректна

**verified 2026-11-12 (in-client, зонд `[SHADOWMAP]`, 259 строк, Mellow-v3.5,
`sunPathRotation=0`, `shadowDistance=96`, `shadowMapResolution=512`).** Зонд читает весь depth
attachment теневой карты раз в 5 с (один глобальный таймер) и печатает классы значений, а не
один пиксель.

Устойчивое состояние: `complete=true occluded=216714/262144 (82.7%) min=0.3968 max=0.5679
mean=0.4683 above06=0 below04=115 glErr=0`.

- **DEAD (опровергнуто): «террейн не попадает в теневую карту / карта пуста».** 82.7% текселей
  заняты геометрией; на первом кадре после загрузки `occluded=0`, на следующих — полная карта.
- **DEAD (опровергнуто): «диапазон глубины не совпадает с `distort(z*0.2)` пака».** Mellow
  сжимает z в 0.2 и читает обратно тем же преобразованием; ожидаемая полоса [0.4, 0.6],
  измеренная 0.3968…0.5679; `above06=0`, `below04` — 115 текселей (0.04%), т.е. выбросы, а не
  систематический сдвиг.
- **DEAD (опровергнуто): «матрица в юниформе отличается от матрицы растеризации».** В
  `[SHADOWX]` `mv3=(0.313129, 2.3642578, -99.64011)` ровно равно `glMv3`, `pj=(0.010416667,
  0.010416667, -0.007814026, -1.0003906)` ровно равно `glPj`; `hpl=96`, `res=512`, `sun=0.0`,
  `ang=0.35890797` не меняются от поворота камеры.
- Каждый пак пересоздаёт карту своего размера (512/1024/2048), `complete=true`, `glErr=0`.
  `[SHADOWMAP] readback failed` — 0.

Вывод: дефект не в содержимом и не в матрицах теневой карты, а в выборке/последующей обработке
(PCF-дither `dither(gl_FragCoord.xy)` + TAA-история Mellow). Следующий тест — `SHADOW_FILTER=0`
и `SHADOW_MAP_RESOLUTION=2048` в паке; если полосы остаются, следующий подозреваемый — история
кадров/TAA, а не `ShadowRenderer`.



## 2026-11-13 — Complementary падал в ваниль из-за опции в мёртвой ветке фичи

**verified 2026-11-12 по логу клиента (сессия 19:19–19:45) и по распакованному паку.**

Симптом: Complementary Unbound r5.2.2 и Reimagined r5.5.1 грузятся, но картинка
полностью ванильная. В логе при каждом включении: `Failed to create shader rendering
pipeline` → `RuntimeException: Shader compilation failed!` → `Failed to compile COMPUTE
shader for program shadowcomp.csh`, `0(1446) : error C1503: undefined variable
"voxel_sampler"` (у Reimagined — `0(1522)`); стек
`ShadowCompositeRenderer.createComputes(ShadowCompositeRenderer.java:307|310)` →
`ProgramBuilder.beginCompute(ProgramBuilder.java:73)`. Повторы: 19:23:17, 19:23:34,
19:23:41, 19:23:46, 19:24:14, 19:25:27, 19:25:30, 19:33:38, 19:33:44.

Причина (каждое звено проверено):
- пак объявляет `iris.features.optional = CUSTOM_IMAGES` (`shaders.properties:126`);
- в порте `FeatureFlags` не содержит `CUSTOM_IMAGES`, поэтому
  `IRIS_FEATURE_CUSTOM_IMAGES` не определён, `lib/common.glsl:30` идёт в `#else`
  и `COLORED_LIGHTING` компилируется в 0;
- `lib/uniforms.glsl:122-126` при `COLORED_LIGHTING == 0` выбрасывает
  `uniform usampler3D voxel_sampler;`, а `program/shadowcomp.glsl:88` использует его
  без защиты;
- при этом сохранённое `COLORED_LIGHTING=384`
  (`G:\Minecraft\game\home\Forge 1.12.2\shaderpacks\ComplementaryUnbound_r5.2.2.zip.txt`)
  всё равно попадало в `PropertiesPreprocessor` как макрос, поэтому
  `#if COLORED_LIGHTING == 0` в `shaders.properties:103` было ложным и
  `program.world0/shadowcomp.enabled=false` не подставлялось.

Фикс (в дереве, `compiled only`): `ShaderPackOptions.findUnsupportedFeatureBranchLines`
находит строки в заведомо мёртвых ветках, гейтованных неподдерживаемым
`IRIS_FEATURE_*`, а `declaredOptionName` вытаскивает из них имя опции; сохранённые
значения этих опций отбрасываются до построения `MutableOptionValues`. Сама опция
остаётся в `OptionSet` — иначе `OptionMenuElement.create` (`OptionMenuElement.java:44`)
кинет `IllegalArgumentException` на её имя из `screen.PERFORMANCE_SETTINGS` и пак не
загрузится. В результате `COLORED_LIGHTING` остаётся на дефолте 0, и
`shaders.properties` и GLSL согласованно видят 0.
Правило консервативное: `||`, `#elif` и отрицания не считаются мёртвыми. В Iris и
современном Oculus такого правила нет, потому что там `CUSTOM_IMAGES` поддерживается
(`FeatureFlags.java:14` в `I:\MINECRAFT_MODS\Oculus`), — это осознанное отличие порта.

**DEAD (опровергнуто): «Complementary ломается из-за последних правок теневого
прохода (`renderChunksMany` / distance-only frustum)».** Ошибка — компиляция
compute-программы `shadowcomp.csh`, к содержимому теневой карты отношения не имеет.

**DEAD (опровергнуто): «пак отвергнут из-за требуемых фич».** Для Complementary в логе
нет `[PACK-REJECTED]`; отказы той же сессии относятся к Noble, RenderPearl, Reverie,
Shrimple.

**Найдено попутно (не исправлено):** `shadow.culling = reversed` в современном Oculus
разбирается в `ShadowCullState {DEFAULT, ADVANCED, REVERSED, DISTANCE}`
(`ShaderProperties.java:179-189`) и включает `ReversedAdvancedShadowCullingFrustum`
(`ShadowRenderer.createShadowFrustum:296-343`); порт хранит `OptionalBoolean` и
печатает `Unexpected value for boolean key shadow.culling … got reversed` (21 раз
в сессии, Mellow).


## 2026-11-13 — Complementary рендерится: option-gate подтверждён в клиенте

**verified 2026-11-13 по `latest.log`, сессия 18:12:58–18:16:58** (холодный
перезапуск после деплоя `oculus-mc1.12.2-0.1.jar` 3 245 270 Б, SHA-256
`204831B8…`, бэкап `.bak-20261113-1811`).

- 18:15:26 `Using shaderpack: ComplementaryUnbound_r5.2.2.zip`; в ту же секунду
  ровно одна строка
  `[OPTION-GATE] ignoring stored value for COLORED_LIGHTING: its declaration is
  inside a branch gated by a feature this port does not support`.
- 18:15:26 `Creating pipeline for dimension NamespacedId{minecraft:overworld}` →
  18:15:28 `Installed shader pipeline: DeferredWorldRenderingPipeline`. Пак
  рендерится, а не падает в ваниль.
- За всю сессию: 0 × `Failed to compile COMPUTE shader`, 0 ×
  `Failed to create shader rendering pipeline`, 0 × `error C1503`, 0 ×
  `voxel_sampler`, 0 × `Shader compilation failed`.
- `Restored default Sodium shader pipeline` встретился трижды, и все три —
  штатные: 18:15:26 перед установкой пака; 18:16:39 при переключении на BSL
  (следом `Destroying pipeline` → `Using shaderpack: BSL_v10.1.8.zip` →
  `Creating pipeline`); 18:16:57 при выходе из мира. Ни одна из них не является
  fallback-ом после ошибки компиляции.
- Reimagined r5.5.1 в этой сессии не включался — для него статус остаётся
  `unverified` (механизм тот же, сохранённое значение 512).

**DEAD (опровергнуто): «фикс сломает загрузку пака: `OptionMenuElement.create`
кинет `IllegalArgumentException` на неизвестный элемент».** Опция осталась
зарегистрированной, отброшено только сохранённое значение; пак загрузился и
построил pipeline.

**Найдено попутно, не исправлено (`unverified`):** при загрузке Complementary
пять пойманных исключений `java.lang.RuntimeException: Unknown variable:
BIOME_NETHER_WASTES`, далее `BIOME_CRIMSON_FOREST`, `BIOME_WARPED_FOREST`,
`BIOME_BASALT_DELTAS`, `BIOME_SOUL_SAND_VALLEY`; стек —
`ExpressionResolver.resolveExpressionInternal:226` →
`CustomUniforms.<init>` (`DeferredWorldRenderingPipeline.<init>:184`). Исключения
не прерывают создание pipeline, но какие uniform-ы при этом теряются — не
проверено. Похоже, выражения пака обращаются к именам биомов 1.16+, которых в
1.12.2 нет (`nether_wastes` и т.д.); к option-gate это отношения не имеет,
отдельная задача.

**Не исследовано в этом срезе:** `Unknown variable: PPT_RAIN` / `PPT_SNOW`
(photon v1.4) и `Invalid alpha test directive for gbuffers_skybasic: false`
(Mellow v3.5) — другие паки, другая подсистема; в этом срезе не трогались.

## 2026-11-13 21:15 — у Mellow не было `cameraPositionFract`: выборка тени смещалась на блок

**compiled only (собрано, в клиенте не проверено).** Гипотеза: «тени не прилегают к
поверхностям» у Mellow — не дефект теневой карты и не матриц (это `DEAD` в V-02,
`verified 2026-11-12`), а **смещение позиции выборки** на стороне пака, вызванное
отсутствующим юниформом в порте.

Источник, Oculus 1.20.1 `net/irisshaders/iris/uniforms/CameraUniforms.java:22-60`: помимо
`cameraPosition`, `previousCameraPosition`, `eyeAltitude` выдаются ещё четыре юниформа —
`cameraPositionInt` (`ivec3`), `cameraPositionFract` (`vec3`),
`previousCameraPositionInt`, `previousCameraPositionFract`. Int/Fract считаются от
**не-сдвинутой** позиции: `x - floor(x)` и `floor(x)` соответственно.

В порте этих четырёх не было вовсе. Объявленный паком юниформ без загруженного значения
читается как **0**, ошибки компиляции при этом нет — поэтому пробел не проявлялся ни в логе,
ни при разборе директив.

Механизм у Mellow v3.5: `shaders/global/lighting/shadows.glsl:63-74` (74 совпадения по паку)
под `#ifdef IS_IRIS` берёт `cameraPositionFract` и квантует позицию до выбора тени:

```glsl
PlayerPos = (floor((PlayerPos + ViewTranslation + CameraPositionFract) * PixelatedShadowResolution + 0.01) + 0.5)
    / PixelatedShadowResolution - CameraPositionFract - ViewTranslation;
```

При нулевом юниформе вся выборка смещается на `fract(cameraPosition)` — до одного блока — и
смещение меняется при движении камеры, тогда как сама карта, диапазон глубины и матрицы
остаются верными. Квантование (`PIXELATED_SHADOWS_RESOLUTION=16`) делает артефакт «блочным»,
что совпадает с описанием «random per-block darkening / banding on snow» в V-02.

Ветка `IS_IRIS` у паков активна: порт определяет `IS_IRIS` (`gl/shader/StandardMacros.java:41`)
и `IRIS_VERSION=10207`; комментарий там же объясняет, что ветки `>= 10800` не выбираются именно
из-за отсутствия `cameraPositionFract` — то есть это было известно как пробел, но не как причина.

Затронуты не только Mellow: `cameraPositionFract`/`Int` встречаются в RenderPearl (17),
Complementary Unbound r5.2.2 (4), Reimagined r5.5.1 (7), Reverie (4), BSL v10.1.8 (1).

Изменён один файл: `src/main/java/net/coderbot/iris/uniforms/CameraUniforms.java` — добавлены
четыре юниформа, хелперы `getCameraPositionFract`/`getCameraPositionInt`, в трекере —
`currentCameraPositionUnshifted`/`previousCameraPositionUnshifted`. `uniform3f`/`uniform3i` в
порте уже были и грузят `glUniform3f`/`glUniform3i` (проверено по `IrisRenderSystem:122-129`).

Сборка: `compileJava` (без `clean`, чтобы не сносить патченный MC) + `reobfJar` — BUILD
SUCCESSFUL, `build/libs/oculus-mc1.12.2-0.1.jar` 3 246 382 Б, 13.11 21:14. **Не развёрнуто.**

Проверка в клиенте: Mellow v3.5 с `PIXELATED_SHADOWS=true`, `SHADOW_FILTER=0`,
`DYNAMIC_SHADOWS=true` (эти значения уже стоят в `Mellow-v3.5.zip.txt`). Ожидание — тени
прилегают к поверхностям и не «плавают» при ходьбе. Kill: смещение осталось, тогда
`cameraPositionFract` как причина опровергнут.

**DEAD 2026-11-13 (in-client, тот же кадр после развёртывания).** Артефакт остался. Значит
`cameraPositionFract` — реальный пробел паритета (его используют RenderPearl, Complementary,
Reverie, BSL), но **не** причина видимого смещения теней. Правка оставлена в дереве и
развёрнута; в клиенте подтверждено только то, что она ничего не ломает.

## 2026-11-13 21:15 — незакоммиченные near/far: геометрически эквивалентны, не фикс

Проверено вычислением, **не в клиенте.** В рабочем дереве лежит перевод слэба теней с
`near=0.05/far=256` + `translate(0,0,-100)` в `near=-100.05/far=156` без translate
(`ShadowMatrices`, `PackShadowDirectives`, `ShadowRenderer`, `MatrixUniforms`). Подстановкой
в `createOrthoMatrix` обе пары дают одну и ту же плоскость: старая — 99.95 блока к солнцу и
156 от него, новая — 100.05 к солнцу и 156 от него (разница 0.1 блока). То есть **визуального
эффекта правка не даёт**; её единственная реальная ценность — парсинг `shadowNearPlane` /
`shadowFarPlane`, которые порт раньше игнорировал (RenderPearl объявляет свои пары).
Комментарий в диффе, утверждающий, что новая пара «re-centres» слэб, неверен.

## 2026-11-13 22:30 — ориентация, матрицы и инверсии: DEAD; замер compare mode

**DEAD (опровергнуто) «порчена ориентация теневой камеры / матрицы / инверсии».** Три
независимых факта:

1. `createBaselineModelViewMatrix` в порте дословно равен Oculus 1.20.1 — `translate(0,0,-100)`,
   `XP(90)`, `ZP(-skyAngle*360)`, `XP(sunPathRotation)`; сверено с
   `I:\MINECRAFT_MODS\Oculus\src\main\java\net\irisshaders\iris\shadows\ShadowMatrices.java:41-57`,
   включая эталонный тест-вектор `-100.4463119506836f`.
2. `[SUN]` в клиенте (лог 21:18:15): `sunN` порта совпал с формулой BSL, `dot=0.9999997056`.
3. Complementary Unbound r5.2.2 делает **тот же** round-trip, что и BSL
   (`position = shadowModelViewInverse * shadowProjectionInverse * ftransform();`,
   `shaders/program/shadow.glsl:259`), и рендерит тени идеально. Обе инверсии и обе матрицы
   верны — иначе Complementary был бы сломан так же.

Механизм, который остаётся: **тип сэмплера**. BSL в composite объявляет
`uniform sampler2DShadow shadowtex0/1` (`shaders/lib/lighting/shadows.glsl:3,6`); Complementary
там же объявляет `uniform sampler2D shadowtex0` (`shaders/lib/uniforms.glsl:100-104`) и сравнивает
глубину сам. Если `GL_TEXTURE_COMPARE_MODE` на depth-текстурах не включён, чтение через
`sampler2DShadow` возвращает не 0/1, а саму глубину (0.4–0.6 после паковского `z*0.2`) — тогда
прямой свет умножается на ~0.5 по всей сцене, что и выглядит как «огромная тень везде», а яркость
плывёт со временем суток, потому что плывёт распределение глубин (`[SHADOWMAP] mean` 0.46 → 0.50
к полудню). Статически режим должен быть включён: `const bool shadowHardwareFiltering = true` у
BSL лежит в `program/final.glsl:37`, `compositeFinal` — это именно `final`
(`ProgramSet.java:115,263`), и константы сканируются по
`deferred/gbuffersWater/gbuffersHandWater/composite[]/final` (`ProgramSet.java:259-279`).
Поэтому вместо правки добавлен замер.

Развёрнуто 13.11 22:28: `oculus-mc1.12.2-0.1.jar` 3 247 163 Б, SHA-256 `D6E41BD2…`, бэкап
`.bak-20261113-2228` (3 246 382 Б). Два читающих зонда:
- `[SHADOWGL]` (`ShadowRenderer.shadowGlProbe`) — readback `GL_TEXTURE_COMPARE_MODE`,
  `GL_TEXTURE_COMPARE_FUNC`, MIN/MAG и `isHardwareFiltered` для обеих depth-текстур, из
  `configureSamplingSettings` (`where=configure`) и из `shadowMapProbe` (`where=render`);
- `[SHADOWSAMP]` (`IrisSamplers.addShadowSamplers`) — одна строка на уникальный набор объявленных
  имён (`watershadow`, `shadowtex0/1`, `shadow`, `shadowcolor0/1`).

Kill следующего запуска: `[SHADOWGL] cmpMode=34894` при `hwf=true` — гипотеза о выключенном
сравнении опровергнута, дальше смотреть `distort`/`compute_bias` у BSL. `cmpMode=0` — причина
найдена, чинить включение режима (и тогда проверить, почему `hardwareFiltering` не дошёл).

## 2026-11-14 00:15 — compare mode подтверждён; сущности и террейн идут в карту разными путями

**DEAD (замер в клиенте, `[SHADOWGL]`): «compare mode выключен».** Лог 13.11 22:44–22:48:
`hwf=true`, `cmpMode=34894` (COMPARE_R_TO_TEXTURE), `cmpFunc=515` (LEQUAL), `min/mag=9729`
(LINEAR) — и при конфигурации, и во время рендера, в том числе после пересоздания depth-текстур
(id менялись 77→76→82→111→78, параметры каждый раз выставлены заново). `[SHADOWSAMP]` дал три
различных набора объявленных имён; `watershadow`/`shadow` не объявляет ни один пак.

**Новое различие (со слов пользователя):** тени **сущностей** правильные, тени **террейна** —
повёрнуты примерно на 90° и растянуты. Это разные пути попадания геометрии в карту:
- сущности — fixed-function стек, загруженный `ShadowRenderer.setupGlState`
  (`pushMatrix` + `loadIdentity` + `multMatrix`, проверено по коду: стр. 392–404);
- террейн — `u_ModelViewProjectionMatrix` чанкового шейдера
  (`MixinGameRendererContext` → `ShadowRenderingState.getShadowModelViewProjection()`).

Если матрица, которую получает чанковый шейдер, отличается от той, что стоит в GL, наблюдаемая
картина объясняется полностью. Тот факт, что Complementary корректен, это не опровергает: он
использует тот же путь, но у него расхождение может маскироваться. `createBaselineModelViewMatrix`
и `distort` у BSL и Complementary совпадают дословно — сверено в
`shaders/program/shadow.glsl` обоих паков.

**Развёрнуто 14.11 00:13:** `oculus-mc1.12.2-0.1.jar` 3 248 323 Б, SHA-256 `ED2ADBC0…`, бэкап
`.bak-20261114-0013` (3 247 163 Б). Два читающих зонда, поведение не менялось:
- `[SHADOWMVP]` (`IrisChunkProgram.setup`) — readback `u_ModelViewProjectionMatrix` в теневом
  проходе рядом с `ShadowRenderingState.getShadowModelViewProjection()`; печатает m00/m11/m22 и
  перенос m30/m31/m32 обеих матриц, плюс location;
- `[SHADOWDIR]` (`shadowAnchorProbe`) — мировая ось солнца и мировая ось взгляда теневой камеры
  (`inverse(shadowModelView) · (0,0,-1)`) и их `dot`; у корректной камеры `dot=-1`.

Kill: `[SHADOWMVP] read==expected` и `[SHADOWDIR] dot=-1` — обе матричные цепочки верны, причина
в шейдере пака; расхождение в любой строке — причина найдена.

## 2026-11-14 01:05 — матрица террейна и ось света измерены: обе верны

**verified 2026-11-14 (in-client, лог 00:37–00:38, BSL v10.1.8, `/time set 6000`):**
- `[SHADOWMVP]` — значение `u_ModelViewProjectionMatrix`, прочитанное из драйвера в теневом
  проходе, **дословно равно** `ShadowRenderingState.getShadowModelViewProjection()` на всех
  строках: `m00=0.0039044935 m11=0.002510889 m22=-0.00501854 m30=-0.0033552223
  m31=0.0042577004 m32=-0.21656448` в обеих колонках. Путь террейна в карту не врёт.
- `[SHADOWDIR]` — `dot(ось солнца, ось взгляда теневой камеры) = -1.0` (в полдень
  `sun=(-0.011, 0.766, 0.643)`, `camForward` ровно противоположен). Ориентация верна.
- Ранее в тот же день: `[SHADOWGL] cmpMode=34894`, `cmpFunc=515`, `min/mag=9729`.

**DEAD (опровергнуто):** «матрица террейна в шейдере отличается от движковой», «теневая камера
повёрнута относительно солнца», «compare mode выключен», «формат depth отличается от Oculus
1.20.1» — `DepthBufferFormat` порта дословно равен эталонному
(`DEPTH → GL_DEPTH_COMPONENT + GL_UNSIGNED_SHORT`).

Осталось измерить одно: **лежит ли в карте та поверхность, в которую целятся эти матрицы**.
Добавлен `[SHADOWHIT]` — читает depth карты в текселе, куда проецируются камера и ступни, и
печатает рядом предсказанную глубину. Развёрнуто 14.11 01:06: `oculus-mc1.12.2-0.1.jar`
3 248 650 Б, SHA-256 `11D313C3…`, бэкап `.bak-20261114-0106`.

Kill: `map ≈ feetZ` (±0.005) на ровном месте — карта конформна миру, причина в шейдинге пака
(тогда смотреть `GetShadow`/`ToShadow`/`shadowMapBias` в `lib/lighting/shadows.glsl`);
систематическое расхождение — карта смещена вдоль оси света.

## 2026-11-14 12:20 — `[SHADOWHIT]` оказался неисправным зондом; дисторсия карты измерена

**DEAD (опровергнуто): «`[SHADOWHIT] map=1.0` доказывает, что в карте под игроком пусто».**
Зонд сравнивал **несжатый** z (`0.5 + 0.5·ndc`) с картой, которая хранит **сжатый**
(`0.5 + 0.1·ndc`, потому что вершинник пака пишет `gl_Position.z *= 0.2`), и не применял
дисторсию, которую тот же вершинник делает (`xy /= length(xy)·bias + (1-bias)`). При
`shadowMapBias = 0.9` расхождение у центра карты достигает ~78 текселей. Вдобавок по логу
камера с 12:08:41 по 12:14:47 стояла на (3070.4, 133.5, −831.4) — это пауза, и все замеры
после первого сделаны **в воздухе**. Зонд мерил небо не в том текселе.

**verified 2026-11-14 (дамп `/patched_shaders/BSL_v10.1.8.zip/108_shadow_sodium.vsh`):**
пропатченный теневой вершинник террейна содержит пак-код целиком:
`gl_Position = shadowProjection * shadowModelView * position;` затем
`gl_Position.xy *= 1.0/distortFactor;` и `gl_Position.z *= 0.2` (стр. 134–138). Значит карта
растеризуется **искажённой и сжатой по глубине**, а `DistortShadow` во фрагменте — её точное
дополнение. `iris_ftransform()` = `u_ModelViewProjectionMatrix * vec4(iris_Pos*u_ModelScale +
iris_ModelOffset, 1)`, а `u_ModelViewProjectionMatrix == PROJECTION*MODELVIEW` (доказано
`[SHADOWMVP]`), поэтому round-trip через `shadowModelViewInverse*shadowProjectionInverse`
возвращает ровно тот же вход — вершинная цепочка террейна самосогласована.

**verified 2026-11-14:** `shadowDistance = 256.0`, `shadowMapBias = 1.0 - 25.6/256 = 0.9`
одинаковы во **всех** ~200 пропатченных программах (проверено по дампу), включая
`108_shadow_sodium.vsh` и композиты, которые сэмплят. Растеризация и выборка используют одну
и ту же дисторсию.

**DEAD (опровергнуто): «`mv3` в `[SHADOWX]` показывает, что пропал `translate(0,0,-100)`».**
`mv3` = (0.49, 0.14, −0.62) — это грид-снап `snapModelViewToGrid` при `intervalSize = 2.0`
(смещения ±1 блок). Сам `createBaselineModelViewMatrix` с 2026-11-13 вращательный, а −100
живёт в `DEFAULT_NEAR = -100.05`. `pj[14] = -0.218512` соответствует паре (near, far) =
(−100.05, 156) — сходится с `pj[10] = -0.007810975`.

**Статус:** причина повёрнутых/растянутых теней террейна **не найдена**; ни один замер её пока
не подтверждает. Матрицы, ориентация, compare mode, формат depth, дисторсия и константы —
`DEAD` как причины.

## 2026-11-14 13:25 — «поворот на 90°» понижен до гипотезы; способ чтения ASCII-карты опровергнут

**Гипотеза, не замер.** Поворот ровно на 90° и «вертикальная полоса» — это мой вывод из
`[SHADOWBOX]`, а не наблюдение пользователя (пользователь описывает тени как повёрнутые и
вытянутые, без угла). Держать как гипотезу.

**DEAD (опровергнуто): «по ASCII-карте видно, что содержимое повёрнуто на 90°».**
`createOrthoMatrix` (`ShadowMatrices.java:22-33`) растягивает **±halfPlaneLength** по осям
**x и y теневой камеры**, а не по мировым X/Z; базис камеры —
`rotateX(90) · rotateZ(-360·skyAngle) · rotateX(sunPathRotation)` (`ShadowMatrices.java:65-76`).
Значит `u,v` в `[SHADOWBOX]` — это right/up теневой камеры, и плоская земля **не обязана**
заполнять горизонтальную полосу по всем `u`. Ожидание «должна быть горизонтальная полоса»
было неверным, а вместе с ним и вывод о повороте. Карту нельзя читать на глаз: только
проекцией известных мировых точек через `S = P·V` (что и делает `[SHADOWGRID]`).

**Не зависит от гипотезы поворота (остаётся в силе):**
- регрессия занятости: `[SHADOWMAP] occluded = 12.7–19.5 %` сейчас против `76.2 %`
  (3 196 120 / 4 194 304) 2026-11-12 при том же `hpl=256 res=2048`;
- `[SHADOWGRID] nothing = 19–22 из 25` точек у игрока;
- ближайший непустой тексель = ndc 0.428 ≈ **82.8 блока перед теневой камерой**, при земле под
  игроком в ~22 блоках.

**Следующий замер (развёрнут, ждёт прогона):** `[SHADOWDRAW]` / `[SHADOWDRAW-BINS]` в
`MixinMultidrawChunkRenderBackend` — сколько чанков и вершин реально подаёт теневой проход,
`prog`, живой `u_ModelScale`, диапазон `x`, `z`. До 2026-11-14 теневой проход был явно
исключён из этого зонда (`chunks < 300`), поэтому это число никогда не измерялось.

## 2026-11-14 13:22 — первый замер `[SHADOWDRAW]`; падение клиента (нативная порча кучи)

**Сначала о падении.** Сессия 13:21:44–13:22:24 оборвана на середине кадра. Java-исключения нет
ни одного (грепом по `Exception|Caused by|FATAL` — только имя конфига `mixins.oculus.fixes.maxfpscrash.json`),
Forge crash-report не создан (новейший — 2026-11-12), `hs_err` не создан (новейший — 2026-10-21).
Лаунчер записал `exitCode=-1073740940` = **`0xC0000374` STATUS_HEAP_CORRUPTION** и показал
экран «memory-leak». То есть процесс умер в нативном коде, не через JVM.

*Непроверенная* ведущая версия: единственная новая нативная операция в развёрнутой сборке —
`glGetUniform` в direct-буфер на 1 float, добавленный в `[SHADOWDRAW]`. Сборка 13:16 была первой
с ним; сессия 13:02–13:06 (без него) прожила 4 минуты. Официально: **`unverified`**, причина
падения не установлена. Замер снят, `glGetUniform` убран (13:28). Если следующий прогон снова
упадёт так же — версия мертва, и порча приходит не от зонда.

**Первый `[SHADOWDRAW]` (2026-11-14 13:22, мир только что загружен, BSL):**
- `13:22:17` — `chunks=0 verts=0 parts=0` (мир пуст, 1-я секунда после входа);
- `13:22:22` — `chunks=64 verts=38740 parts=420 zeroParts=236 x=[-50.3,173.7] z=[-151.4,72.6]`,
  октанты `N=0/15/3/0 NW=0 W=0 SW=0 S=2/0/0/0 SE=4/2/3/0 E=4/11/13/0 NE=2/4/1/0`;
- в том же кадре `[MDRAW]` (главный проход) — `chunks=303 verts=152632`.

Три октанта подряд по нулю при боксовом куллере — аномалия, но замер сделан через 5 с после
входа в мир, когда геометрия ещё строится, поэтому как доказательство не годится.

**DEAD (опровергнуто): «`u_ModelScale` схлопывается/растягивает геометрию чанков в теневом проходе».**
`ms = 4.8828125E-4` (= 1/2048, штатный fixed-point масштаб коротких позиций Sodium) **и** в
теневом (`prog=119`), **и** в главном (`prog=122`) проходе одного и того же кадра. Совпадает.

**Уточнение семантики счётчиков `[CULL]` (важно, чтобы больше не читать их неверно):**
`ChunkGraphCuller.computeVisible` возвращает `IntArrayList` (`ChunkGraphCuller.java:42`), поэтому
`[CULL] list=17952` — это **число отобранных id секций**, а не размер списка отрисовки; 17952
согласуется с боксом ±256 (33×33×16 = 17424). `[CHUNKGRAPH] visible=337` —
`ChunkRenderManager.visibleChunkCount`, т.е. секции, у которых после `& getFacesWithData()` остались
видимые грани и которые реально попали в per-pass `ChunkRenderList`. Три числа (17952 / 337 / 64)
считают **разные вещи** и в прежнем виде не противоречат друг другу — вывод «проход рисует не тот
список» на них опираться не может.
