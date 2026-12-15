# Agent handoff

### 2026-12-15 (2) — волна 2 развёрнута (images, shadowcolor, emission, UI-03/04)

**Сделано/развёрнуто:** commit `1ee88804f` M-02 (кастомные `image.*`), `a584ccf64` M-04
(`shadowcolor0..7`), `1ab20f0c8` M-05 (`at_midBlock.w` emission), `3f523849a` UI-03/UI-04
(клики/слайдер), `7a0690adb` — флаги `CUSTOM_IMAGES`/`HIGHER_SHADOWCOLOR`/`BLOCK_EMISSION_ATTRIBUTE`
+ `supportsImageLoadStore`; `19e1b973f`, `28df9dec4` — фиксы сборки/`PixelType`.
Jar `oculus-mc1.12.2-0.1.jar` 3 281 916 Б, SHA-256
`CF495D7FE19891D30786E60B44EEC5603F44929C22E59A9AA4AF7A504DA4456F`, бэкап `.bak-20261215-2221`.
Статус — `compiled only`, в клиенте `unverified`.

**Проверить следующим запуском (затем `log-probe`):**
1. Меню шейдеров: первый клик по кнопкам срабатывает; после смены вкладки/экрана нет активного
   ползунка/курсора.
2. Shrimple_v0.12: после флагов `COMPUTE_SHADERS` + `CUSTOM_IMAGES` должен перестать отклоняться
   (если ещё отклоняется — какая required-фича не принята). Noble/RenderPearl/Reverie всё ещё
   требуют `SSBO` (M-03) — ожидаемо отклоняются.
3. BSL v10.1.8 / Complementary (optional `CUSTOM_IMAGES`): `IRIS_FEATURE_CUSTOM_IMAGES` появляется,
   `image.*` создаются (`voxel_img` и т.д.) — смотреть `glGetError`/отсутствие 1286/ошибок компиляции,
   ошибки создания изображений в логе.
4. M-02: `GlImage`/`ImageClearPass` на `glClearTexImage` (GL4.4/ARB_clear_texture) — если драйвер
   без расширения, 1D/3D clear не выполняется (записано как ограничение).
5. M-05: `at_midBlock.w` у светящихся блоков (RenderPearl/Bliss/Reverie/Mellow); проверить, что
   обычные паки (BSL/Comp) не сломались.
6. M-04: Reverie проходит required-флаги только если есть `SSBO` (нет) — пока отклоняется;
   паки с `shadowcolor0..7` парсятся; теневой FBO всё ещё `{0,1}` (хвост в kanban).

**Известные открытые:** `[GLCHK] post-shadow err=1282`; `Unknown variable: BIOME_* / PPT_RAIN /
PPT_SNOW` (R-04); хвосты M-02/M-04/M-05 в kanban («Волна 2 — хвосты после воркеров»);
волна 3 — M-03 SSBO, M-13 (проверить, что shadowcomp уже диспатчится), A-01/A-02, S-01 (вода).

### 2026-12-15 — волна 1 собрана и развёрнута

**Сделано (коммиты):** `197dc2f4f` M-09/M-07/M-08 (граница `compositeCompute`, парсинг
`gbuffers_block_translucent`, парсинг `begin`), `9d7ac08f2` M-10/M-12 (`mc_chunkFade`,
`cloudTime`), `143578e5a` M-01 (`FeatureFlags`: регистр, alias, `REVERSED_CULLING`,
`FADE_VARIABLE`), `6a3dea350` + `491b54c27` M-11 (`particles.ordering` + фазы, фикс `@Shadow`),
`163c047db` UI-01/UI-02 (порядок опций/профилей, прозрачное меню шейдеров), `9278ebc5f`
DEF-15 (`docs/analysis-2026-12-15-reported-shader-defects.md`).

**Развёрнуто:** `oculus-mc1.12.2-0.1.jar`, 3 263 719 Б, SHA-256
`9CEB9F94C1C8BB3AB3FB4CEB9F317624623820F2814F2A8E539AD4E6BB40B824`, бэкап
`.bak-20261215-2141`. Игровой Relictium — сборка от 2026-12-12 (`CA028DF8…`), не менялся.
Статус всего среза — `compiled only`, в клиенте `unverified`.

**Проверить следующим запуском (затем `log-probe`):**
1. Меню шейдеров: полупрозрачный фон без земли; значения опций и профили идут в порядке пака
   (BSL/Solas: low→medium→high→ultra), нет визуальных регрессий экранов.
2. BSL v10.1.8 / RenderPearl / Reverie: шейдеры с `mc_chunkFade` компилируются (раньше
   программа падала), TSL-нет; `[OPTION-GATE]`/`[SHADOWCULL]` без изменений.
3. Миксины M-11 применяются без ошибок (`ArrayDeque.isEmpty/iterator` в `renderParticles`,
   `GlStateManager.disableFog()` в `renderWorldPass`, `ParticleDigging.sourceState`).
   Частицы при `particles.ordering=mixed` (BSL/Comp) не дублируются и не пропадают; свет/туман
   после позднего прохода восстановлены. Если миксин не применился — смотреть
   `MixinLevelRenderer`, `MixinParticleManager`.
4. Shrimple после будущих M-02/M-03 всё ещё отклонён по `CUSTOM_IMAGES`/`SSBO` — это ожидаемо.
5. `FeatureFlags`: обязательные флаги Noble/RenderPearl/Reverie/Shrimple по-прежнему
   отклоняются (не заявлять неподтверждённое); optional `REVERSED_CULLING`/`FADE_VARIABLE`
   теперь дают `IRIS_FEATURE_*`.

**Дальше:** волна 2 из `docs/kanban.md` (M-02 `image.*` + `CUSTOM_IMAGES`, M-03 SSBO,
M-04 `HIGHER_SHADOWCOLOR`, M-05 `at_midBlock.w` + `BLOCK_EMISSION_ATTRIBUTE`, M-06 tessellation),
затем M-13 (`shadowcomp.csh`), A-01/A-02 и дефекты по приоритету DEF-15 (S-01: `depthMask(false)`
на TRANSLUCENT — вода со стороны у всех паков).

### 2026-12-14 — справочник взаимодействий паков с Iris

Создан `docs/shader-pack-interactions.md`: таблицы «контракт Iris → состояние порта», «пак →
фичи/директивы/программы», «пак → атрибуты/директивы рендера», «пак → статус в клиенте».
Данные — повторный скан `Shaders_examples` (`docs/tmp_feature_scan.ps1`/`.txt`) + `docs/tmp_shader_audit.txt`,
ссылки на современный Iris/Oculus и `docs/kanban.md`. Ссылка в `AGENTS.md` **не добавлена**:
`edit` по `AGENTS.md` отклонён правами инструмента; добавить вручную строку в таблицу
«Ссылки на источники»: `| Взаимодействия шейдеров с Iris (таблица всех тестируемых паков) | docs/shader-pack-interactions.md |`.

Ключевые пробелы, подтверждённые кодом на 2026-12-14 (подробности — в справочнике): порт
отклоняет 4 пака из-за отсутствующих `FeatureFlags` (Noble, RenderPearl, Reverie, Shrimple);
нет парсеров `image.*` (10 паков) и `bufferObject.*`/SSBO (4 пака); нет `gbuffers_block_translucent`
(6 паков), `begin` (Mellow, Reverie), `particles.ordering` (9 паков), `mc_chunkFade`
(BSL v10, RenderPearl, Reverie), `cloudTime` (Shrimple), `HIGHER_SHADOWCOLOR` (Reverie),
`at_midBlock.w` (RenderPearl), tessellation `.tcs/.tes` (Shrimple). Плюс баг `ProgramSet:112`
(цикл по `deferred.length` для массива `composite.length`). Custom uniforms (`uniform.*`)
в порте уже разобраны (`ShaderProperties:171-181`, `CustomUniforms`), старая запись B1 матрицы устарела.

### 2026-12-12 — фейерверк, затем диагностика рендера и FPS

`implemented`: удалён `MixinFireworkSparkParticle` и его запись в `mixins.oculus.fantastic.json`. Искрам больше не навязывается слой 1. Приёмка (`unverified`): Aurora Fantasy 5.6, фейерверк с эффектом Trail, проверить и основную искру, и хвост; отсутствие `Ticking Particle` / `Invalid call to Particle.setMiscTex` после повторных запусков. Если вылет повторится, подмена слоя не была достаточной причиной. `mc-source` вернул ошибку.

Не смешивать срезы до проверки в клиенте. Следом локализовать `GL_INVALID_OPERATION` в теневом проходе Aurora и отдельно проверить расхождение `MID_BLOCK` в oneshot. Первый кандидат на оптимизацию без снижения качества — синхронные debug-readback в `DeferredWorldRenderingPipeline` и `ShadowRenderer` (T2); изолировать их от обычного режима, сохранив возможность включить диагностику. Замерять время кадра и просадки в одинаковой сцене и настройках: Relictium, Oculus без пака, Oculus с тем же паком. Не обещать равенство FPS режиму без шейдеров.

`compiled only`: чистая сборка после остановки Gradle-демонов прошла, reobf JAR установлен (`3756247877FDF66A83D10341C9FA0A64D358E0767A59979DA67BEE7E341703EE`, бэкап `.bak-20261212-202220`). Помимо отсутствия вылета, проверить текстуру, прозрачность и маршрут рендера искры: перехват `renderParticles` не удалён, но текущий `PARTICLES → DEFAULT` сам по себе не подтверждает паритет с Iris.

### 2026-12-12 — перепроверка совместимости с Relictium

Обновлён compile-time JAR Relictium. `clean compileJava reobfJar` прошёл; новый Oculus развёрнут в Forge 1.12.2 (`A2086538186F10F1D5B9FFFBD43A7FE4AD416F7BA7D976AAD0E7BEFF3AD14239`, предыдущий `.bak-20261212-2005`). Runtime Relictium уже актуален (`CA028DF8…`). Связка с новым Oculus — `compiled only`, в клиенте `unverified`. Исходники модов не менялись.

Следующий прогон: Aurora Fantasy 5.6 на той же сцене без фейерверка (террейн, вода, тени, `[GLCHK]`), затем отдельно фейерверк в тестовом мире, чтобы не смешивать падение частицы с диагностикой шейдеров. После прогона — `log-probe`. Для соответствия R-10 отдельно проверить включённые атрибуты в реальном VAO, включая oneshot `MID_BLOCK`, и анимацию листвы/травы в BSL/Complementary. Не считать старое отсутствие атрибутов в базовом VBO доказательством дефекта активного XHFP. Остальные находки — `docs/evidence-log.md`, 2026-12-12.

### 2026-11-16 (3) — S-1 развёрнут: матрица прохода публикуется проходом (архитектура Iris)

**Сделано:** `PassMatrices` + публикация model-view в `RenderGlobalLevelRenderer.renderChunkLayer`
(из pose stack прохода, очистка в `finally`) + `IrisChunkProgram.setup` читает её вместо глобального
флага `ShadowRenderingState`. `ShadowRenderingState.getShadowModelView()` удалён. Relictium не менялся.
План целиком — `docs/plan-2026-11-16-shadow-and-chunk-attributes.md`, доказательства —
`docs/evidence-log.md`, запись «2026-11-16 (4)».

**Развёрнуто:** `oculus-mc1.12.2-0.1.jar`, 3 259 183 байта, SHA-256
`9D066CDF9CC3E6BD3DB62E46AF23C0DF0E6701B404C7B53EB2D3D04A0BB5F43E`,
бэкап `oculus-mc1.12.2-0.1.jar.bak-20261116-2219`.

**Проверить следующим запуском:**
1. Sundial / Mellow / Pastel: тени не вращаются с камерой (если у Pastel остался симптом — он вне этой
   ветки, следующий подозреваемый в его `WavingBlocks`/`mc_midTexCoord`).
2. BSL / Complementary: регрессии нет, трава по-прежнему не шевелится — это ожидаемо до R-10.
3. `[SHADOWMVP]` без изменений (≤1e-6).

**Дальше:** R-10 (Relictium: формат чанк-вершин + мешер + привязки) — отдельный проект, карточка в
`docs/kanban.md`. После неё — S-3 (`BlockContextHolder` fallback) и S-4 (near/far `0.05/256`).

### 2026-11-16 (2) — точка возобновления: `iris_ModelViewMatrix` в shadow-проходе исправлен, развёрнут

**Сделано:** в теневом проходе `iris_ModelViewMatrix`/`iris_NormalMatrix` теперь берутся из shadow
model-view (`ShadowRenderingState.getShadowModelView()` + ветка в `IrisChunkProgram.setup`), вне его —
из `gbufferModelView`, как раньше. Причина: OptiFine грузит shadow model-view в GL-стек, поэтому
`gl_ModelViewMatrix` пака в тенях — теневая матрица (байткод `Shaders.setCameraShadow`, чтение
`GL_MODELVIEW_MATRIX`), а `gbufferModelView` в том же методе остаётся камерной. 15 паков строят теневое
положение от `gl_ModelViewMatrix`; главные — Sundial (`Shadow.vert:70`+`:125`), Mellow (`shadow.vsh:499`
waving, `:552`), плюс Bliss/photon/Noble/Reverie/Shrimple/Solas/superDuperVanilla/Aurora/RenderPearl.
Доказательства — `docs/evidence-log.md`, запись «2026-11-16 (2)».

**Добавлен зонд:** `[SHADOWBAND]` — `[SHADOWMAP]` теперь печатает `stage=terrain|final` и гистограмму
8 бинов по глубинам < 0.999; два readback в одном 5-секундном окне (после непрозрачного террейна и в
конце прохода). Нужен для Sildur's: его `shadow.vsh:23` держит всю геометрию в 0.4167…0.5833, а карта
показывает 8-11 % texel'ов вне этой полосы (у остальных паков ≤ 0.9 %).

**Опровергнуто:** гипотеза «const-директивы из include не доходят до `PackShadowDirectives`» —
`sourceProvider` уже отдаёт include-развёрнутый текст, а 1024 у Sildur's берётся из сохранённых опций
(`shaderpacks/Sildur's ... .txt`: `shadowMapResolution=1024`). Карта и шейдер согласованы.

**Развёрнуто:** `oculus-mc1.12.2-0.1.jar`, 3 258 216 байт, SHA-256
`29004E9C9D2CFA7C39B00EFF315C1501094D2D9F829D5A461FA43BB3B38E1DBA`,
бэкап `oculus-mc1.12.2-0.1.jar.bak-20261116-2026` (предыдущий — `B58D044F…`, `bak-20261116-2016`).

**Проверить следующим запуском:**
1. Mellow / Sundial / Pastel: тени больше не вращаются вместе с камерой. Если у какого-то пака симптом
   остался — он не в этой ветке, следующий шаг C-02 (индексы атрибутов 10/11/12/13).
2. Sildur's: в `[SHADOWMAP]` сравнить `stage=terrain` и `stage=final` — появились ли texel'ы вне полосы
   0.4167…0.5833 уже после террейна или только после сущностей; куда указывает `hist`.
3. BSL и Complementary без регрессии (BSL был `verified 2026-11-15`).

**Дальше по плану:** C-02 (= A-01, индексы 10/11/12/13) → C-04 (зонд лавы) → C-03 (Sildur's по гистограмме)
→ C-05 (GUI пака внутри Sodium).

### 2026-11-16 — точка возобновления: C-01 (`shadow.culling`) реализован и развёрнут, ждёт прогона

**Сделано:** четырёхсостоятельный `shadow.culling` по modern Oculus — `ShadowCullState`, парсинг
(`true`/`false`/`reversed`), `voxelDistance`, `ReversedAdvancedShadowCullingFrustum`, а DEFAULT
больше не падает в distance-only (порт-костыль 2026-11-12 убран). Постоянная строка
`[SHADOWCULL] state=… voxel=… distanceRenderMul=… voxelDistance=…` на создание пайплайна.
Файлы и доказательства — `docs/evidence-log.md`, запись 2026-11-16.

**Опровергнуто:** «все четыре проблемных пака объявляют `reversed`» — неверно (Aurora/E-LITE `true`,
Sundial без директивы, BSL `reversed` и при этом рабочий). Подробности и таблица — в evidence-log.

**Развёрнуто:** `oculus-mc1.12.2-0.1.jar`, 3 257 838 байт, SHA-256
`14D98C35598C6190D6D55D31AF242841F249860FC80424A276E99FAE8B8333E5`,
бэкап `oculus-mc1.12.2-0.1.jar.bak-20261116-1926`.

**Проверить следующим запуском (в этом порядке):**
1. `[SHADOWCULL]` по каждому паку: BSL/Complementary/Bliss/Mellow/photon/Reverie/Shrimple/Solas →
   `REVERSED`; Aurora/E-LITE → `ADVANCED`; Sundial/Noble/Pastel/RenderPearl/Sildur's → `DEFAULT`.
2. В логе не должно быть `Unexpected value for boolean key shadow.culling`.
3. BSL и Complementary визуально не регрессировали (BSL был `verified 2026-11-15`).
4. Симптом «тени за камерой» — на том паке, где пользователь его видел. Если остался: ветка culling
   оправдана, следующий подозреваемый — снап сетки `ShadowMatrices.createModelViewMatrix`
   (`intervalSize`), проверять пробой, а не гаданием.

**Дальше по плану:** C-02 (= A-01, индексы атрибутов 10/11/12/13) → C-04 (зонд лавы) → C-03
(Sildur's) → C-05 (GUI).

### 2026-11-15 — точка возобновления: три симптома пользователя расследованы, код не менялся

Разобраны все четыре жалобы пользователя; новые карточки C-01…C-05 в `docs/kanban.md` (раздел «New
active cards»), доказательства — `docs/evidence-log.md` (запись 2026-11-15 «три фикса симптомов»).

**Что делать следующим срезом, по порядку:**
1. **C-01 (= R-02)** — `shadow.culling=reversed`: 4/4 проблемных пака (Mellow, Sundial, Aurora,
   E-LITE) объявляют `reversed`, порт отвергает → distance-only `BoxCullingFrustum` → тени
   привязаны к камере. Парсить 4-стейтний enum по modern Oculus (`ShadowCullState` +
   `ReversedAdvancedShadowCullingFrustum`).
2. **C-02 (= A-01)** — индексы атрибутов 10/11/12/13: Sundial `Shadow.vert:122-129` добавляет
   `shadowOffset` (зависит от `mc_midTexCoord`!) прямо к `gl_Position.xy` — с неправильным bind
   геометрия уезжает с карты. Принимается по `[SHADOWMAP]` occupancy (9.7 %) и `nothing` (21).
3. **C-04** — расширить `[MATID]` зонд на лаву (одна строка в `MixinChunkBuildBuffers:78`), прогон
   Complementary: ожидаем `blockId=10068` (`block.10068=lava flowing_lava`).
4. **C-03** — Sildur's шум: движковая часть `verified` исправна (`[SHADOWGL]` cmpMode/cmpFunc/LINEAR,
   карта 0.35–0.71); сначала меню пака, не угадывать.
5. **C-05** — GUI: host pack-настроек внутри `SodiumOptionsGUI` (сейчас `MixinSodiumOptionsGUI`
   только редиректит на standalone экран).

**Развёрнутый джар не изменился** — `oculus-mc1.12.2-0.1.jar`, SHA-256 `FA8951CB…`
(бэкап `.bak-20261115-1333`).

### 2026-11-15 (утро) — точка возобновления: план по атрибутному контракту (ничего не развёрнуто)

**Новые документы этой сессии:**
- `docs/research-2026-11-15-render-architecture.md` — исследование: рендер-API MC 1.17+, новейший
  Iris (ShaderLoadingMap, phase machine), современный Sodium (20-байтная вершина, UBO, visibility
  longs, BSP-сорт), Nvidium/Meshelium/Canvas, GPU-driven/MDI источники.
- `docs/plan-2026-11-15-performance-overhaul.md` — **TODO по производительности. NOT STARTED**,
  выполняется только после закрытия всех карточек совместимости (A-01/A-02/B-…/R-…/V-…) и явного
  подтверждения пользователя. Цель: CPU-light рендер, memory/draw-call reduction, GPU как настройка.
  Внутри: измеренные инвентарные числа (180 974 строк Oculus, 100 TEMPORARY-зондов в 24 файлах,
  44-байтная вершина против 20 у Sodium, O(programs×uniforms) push), workstreams P-0…P-9 с
  acceptance-критериями, и досье источников (CHC++, Laine&Karras, GigaVoxels, arXiv 2412.04459 /
  1911.06001, Lysenko/0fps, VoxelSpace, Meshelium TECHNICAL.md, Our Machinery, Handmade Hero,
  SpacetimeDB/BitCraft) — все ссылки проверены веб-фетчем 2026-11-15.

Сессионная сессия была аналитическая: найдена и доказана причина «теневая карта ездит/пустая у некоторых паков»
и причина «паки Pearl/Shrimple/Reverie не поддерживаются». **Нового джара нет** — последний
развёрнутый `oculus-mc1.12.2-0.1.jar` (SHA-256 `FA8951CB…`, бэкап `.bak-20261115-1333`) с фиксом
`iris_ModelOffset` → слот 4; он `verified` в клиенте (`moff=4` у BSL, `nothing=0`).

**Что делать следующим срезом (подробности в `docs/kanban.md`, раздел «Attribute contract»):**

1. **A-01** (S): `IrisChunkShaderBindingPoints` → `TANGENT=12, MID_TEX_COORD=11, BLOCK_ID=10,
   MID_BLOCK=13`; то же на ванильном пути (`ProgramCreator:24-27`,
   `DeferredWorldRenderingPipeline:809-812`); пост-линк аудит `[ATTR AUDIT]` в
   `IrisChunkProgramOverrides.createShader` и `ProgramCreator`. Принимается по `[ATLAS BIND]`
   (`ent=10 mid=11` у всех паков) и падению `nothing` у Sundial с 21.
2. **A-02** (S): fallback `mc_Entity.x` на `Block.getIdFromBlock` в `BlockContextHolder.set`.
   Принимается по `[MATID]` + визуальной проверке BSL/Complementary.

**Опасности при исполнении:** индексы 6..9 после A-01 освобождаются — убедиться, что никто больше их
не занимает (grep `new ShaderBindingPoint(`); `at_midBlock` у 패ков объявлен как `vec4`, так что
MID_BLOCK должен давать 4 байта (B-11,byte 43 свободен в 44-байтной вершине — менять stride не нужно).

**Закрытые вопросы этой сессии (не поднимать снова):**
- «Sundial ломается из-за матриц/проекции» — DEAD (матрицы `verified` корректны; причина —
  `layout(location=10/11)` поверх binds 8/7).
- «паки отказываются из-за отсутствия SSBO-infra» — частично DEAD: RenderPearl/Shrimple/Reverie
  отказываются **только по `FeatureFlags`**; compute/images/buffer-blending в порте уже есть.
- «переход на core-profile решит проблему» — DEAD (см. kanban «Why not GL3/GL4 core»).

### 2026-11-15 13:33 — точка возобновления: привязка `iris_ModelOffset` к слоту 4

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 255 237 Б, SHA-256 `FA8951CB…`, бэкап
`.bak-20261115-1333`. Изменение: `IrisChunkProgramOverrides.createShader` теперь вызывает
`.bindAttribute("iris_ModelOffset", ChunkShaderBindingPoints.MODEL_OFFSET)` — раньше этот атрибут
оставался на усмотрение линковщика, и у BSL теневые программы получали слот 3 (LIGHT_COORD)
вместо 4 (MODEL_OFFSET). Подробности и замеры — `docs/evidence-log.md`, запись 2026-11-14.

**Что проверять в этом прогоне (BSL, `/time set 6000`, постоять на земле 20 с):**
1. `[ATLAS BIND]` для теневой программы (`prog=12`, `prog=119`): `moff` должен стать **4**
   (было 3). Это первичная проверка фикса, не косвенная.
2. `[SHADOWMAP]` занято: было 11.8–18 %, у Complementary 42.9–76 %. Должно вырасти.
3. `[SHADOWGRID]`: `nothing` должен упасть с 20 к ~5, `rawCorrect` — вырасти с 0.
4. PNG-проба должна перестать быть «веером» и стать диском, как проба 5 (Complementary).
5. Визуально: земля должна получить нормальные тени, сплошное растянутое пятно исчезнуть.

**Если `moff` остался 3** — значит `.bindAttribute` не доехал до линковки (проверить, что
деплоился `oculus-mc1.12.2-0.1.jar`, а не `-all`), и версия «индекс выдаёт драйвер» неверна.

**Внимание:** PNG-файл пишется с задержкой в 30 с, поэтому номер пробы отстаёт от смены пака.
В прошлом прогоне `shadowmap-probe-8.png` был Complementary, а не BSL. Соответствие брать из
`[SHADOWPNG] wrote` + ближайшего `Using shaderpack`, а не из номера.

### 2026-11-14 13:40 — точка возобновления: дамп карты теней в PNG

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 255 202 Б, SHA-256 `ECFFC392…`, бэкап
`.bak-20261114-1338`.

**Новый зонд `[SHADOWPNG]`**: `shadowMapProbe` уже читает всю depth-текстуру в `float[]`; теперь
она раз в 30 с пишется в `<gameDir>/shadowmap-probe-<n>.png` (512×512, очищенные тексели чёрные,
диапазон 0.25…0.60 растянут на 8 бит). Причина: 32×16 ASCII не различает «в карте силуэт
ландшафта, но выборка идёт не тем преобразованием» и «в карте одно растянутое пятно» — а это два
противоположных ремонта. Файл пишется через `Minecraft.gameDir` (`public final File`,
Minecraft.java:307 — проверено `mc-source`).

**Что установлено по пакам (patched_shaders, проверено `iris-ref`):** у BSL и Complementary
вершинная дисторсия и фрагментная дисторсия — одна и та же алгебра
(`xy *= 1/(dist*bias + 1 - bias)`, `z *= 0.2`), то есть симметричны, и разницей между паками быть
не могут. Оба терраин-прохода (`010_gbuffers_basic.fsh:91-165`, `009_gbuffers_basic.fsh:353-415`)
строят shadow-координату одинаково: `mat3(shadowModelView)*pos + shadowModelView[3].xyz`, затем
покомпонентно `shadowProjection[0].x/[1].y/[2].z` + `[3].xyz`, затем дисторсия, затем
`shadow2D`. Оба читают `[3].xyz` (столбец трансляции). Всё это верно только при **ортографической**
`shadowProjection` — при перспективной радиус в вершиннике отличается в `w` раз.
BSL дополнительно гасит тени за пределами бокса: `shadowFade = clamp(100 - 100*max(|raw.x|,|raw.y|))`
(`:145`), Complementary гасит по дистанции (`009:491`).

**Следующий прогон:** BSL, `/time set 6000`, постоять на земле 20 с. Затем смотреть PNG и
`[SHADOWMAP]`/`[SHADOWGRID]` в том же окне. Если снова падение с `0xC0000374` — версия про зонд
мертва.

### 2026-11-14 13:30 — точка возобновления: падение на входе в мир + первый `[SHADOWDRAW]`

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 254 375 Б, SHA-256 `CF97AC44…`, бэкап
`.bak-20261114-1328`.

Измения в этой сборке относительно 13:17 — **только зонд**, поведения нет:
- `[SHADOWDRAW]` больше не читает `u_ModelScale` через `glGetUniform` (вопрос закрыт:
  значение 1/2048 совпадает в обоих проходах). Остались `prog`, `chunks`, `verts`, `parts`,
  `zeroParts`, октанты, `x/z`.
- Лимитер переделан: окно 5 с открывает **бюджет 3 строки** (solid/cutout/translucent), а не
  одну. Одна строка на окно делала `chunks` двусмысленным.

**Падение 13:22.** `exitCode=-1073740940` = `0xC0000374` STATUS_HEAP_CORRUPTION, Java-исключения
нет, crash-report и `hs_err` не созданы, лог обрывается на середине кадра. Причина **`unverified`**;
ведущая версия — снятый ныне `glGetUniform`, и следующий прогон её либо подтвердит, либо убьёт.

**Первый замер `[SHADOWDRAW]`:** `chunks=0` на 1-й секунде, `chunks=64` на 5-й при `[MDRAW]
chunks=303` в том же кадре; `[CULL] list=17952` — это `IntArrayList` отобранных id секций, а не
список отрисовки, поэтому прежнее «проход рисует не тот список» на этих числах не держится.

**Следующий прогон, что читать:**
1. Не упало ли снова с тем же кодом (если да — версия про зонд мертва).
2. `[SHADOWDRAW]` в **установившемся** режиме: три строки подряд = три слоя. Ожидание при
   корректной работе — сотни-тысячи чанков, все 8 октантов непустые. Сейчас в архиве есть только
   замер через 5 с после входа в мир, он не годится как доказательство.
3. `[SHADOWMAP] occluded` в том же окне — должно быть заметно выше 12–19 %.

### 2026-11-14 12:20 — точка возобновления: карта теней как ASCII-сетка

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 250 109 Б, SHA-256 `EDACEA20…`, бэкап
`.bak-20261114-1220`. Правок поведения нет, три читающих зонда:
- `[SHADOWBOX]` — bbox и центроид всех непустых текселей карты плюс ASCII-сетка 32×16
  (первые 4 печати за сессию). Не зависит от того, стоит ли игрок на земле.
- `[SHADOWHIT]` — теперь применяет ту же дисторсию, что вершинник пака (`bias=0.9`), и
  сравнивает с **сжатой** глубиной (`0.5 + 0.1·ndc`), а не с несжатой.
- `[SHADOWMVP]`, `[SHADOWDIR]`, `[SHADOWX]`, `[SHADOWMAP]` — без изменений.

Почему: прошлый прогон дал `map=1.0` на всех 31 замерах, но зонд не применял дисторсию
(`shadowMapBias=0.9` → у центра карты расхождение ~78 текселей) и сравнивал несжатый z со
сжатой картой; к тому же камера с 12:08:41 до 12:14:47 стояла на (3070.4, 133.5, −831.4) —
пауза, все замеры в воздухе. Прибор был неисправен, вывод недействителен.

**Что уже `DEAD` как причина** (см. evidence-log 2026-11-14 12:20 и раньше): матрицы террейна
(`[SHADOWMVP]` read == expected), ориентация камеры (`dot=-1`), compare mode, формат depth,
дисторсия и её константы (одинаковы во всех программах).

Следующий запуск: BSL, `/time set 6000`, **встать на ровное открытое место**, не ставить игру
на паузу, постоять 15–20 с, затем посмотреть на склон, где тени видны. Нужны `[SHADOWBOX]`
(со сеткой), `[SHADOWHIT]`, `[SHADOWX]`, `[SHADOWMAP]`.

Kill: сетка `[SHADOWBOX]` показывает связный ландшафт, а `[SHADOWHIT]` при дисторсии даёт
`map ≈ predC` (±0.01) — карта верна, причина в шейдинге пака. Пустой/смещённый центр сетки или
`|map − predC| > 0.05` — карта не конформна миру, искать, кто её так растеризует.

### 2026-11-14 01:06 — точка возобновления: `[SHADOWHIT]`, карта против мира

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 248 650 Б, SHA-256 `11D313C3…`, бэкап
`.bak-20261114-0106`. Добавлен один читающий зонд `[SHADOWHIT]` (в `shadowMapProbe`): читает
depth карты в текселе, куда проецируются камера и ступни, и печатает рядом предсказанную глубину.

**Что уже измерено и верно** (`verified 2026-11-14`, лог 00:37–00:38, BSL, `/time set 6000`):
`[SHADOWMVP]` read == expected дословно; `[SHADOWDIR] dot = -1.0`; `[SHADOWGL] cmpMode=34894
cmpFunc=515 min/mag=9729`; `DepthBufferFormat` равен эталону. Матрицы, ориентация, режим сравнения
и формат — `DEAD` как причины.

Следующий запуск: BSL, `/time set 6000`, встать на **ровное открытое место** (не на склон) и
постоять 10–15 с. Нужен `[SHADOWHIT]` (и `[SHADOWX]` для контекста).

Kill: `map ≈ feetZ` в пределах ~0.005 — карта конформна миру, причина в шейдинге пака (тогда
смотреть `GetShadow`/`ToShadow`/`shadowMapBias` в `lib/lighting/shadows.glsl`, стр. 135–150);
систематическое расхождение — карта смещена вдоль оси света, искать источник.

### 2026-11-14 00:15 — точка возобновления: замер матрицы террейна в теневом проходе

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 248 323 Б, SHA-256 `ED2ADBC0…`, бэкап
`.bak-20261114-0013` (3 247 163 Б). Правок поведения нет, только два читающих зонда:
- `[SHADOWMVP]` — readback `u_ModelViewProjectionMatrix` в чанковом шейдере во время теневого
  прохода рядом с матрицей, которую считает движок;
- `[SHADOWDIR]` — `dot(мировая ось солнца, мировая ось взгляда теневой камеры)`, у корректной
  камеры `-1`.

Почему: пользователь уточнил, что тени **сущностей** правильные, а тени **террейна** повёрнуты
примерно на 90° и растянуты. Сущности идут в карту через fixed-function стек, террейн — через
`u_ModelViewProjectionMatrix`; это единственный канал, различающий их. Compare mode уже
подтверждён включённым (`[SHADOWGL] cmpMode=34894`), матрицы/инверсии/ориентация солнца — `DEAD`
(evidence-log 2026-11-14 00:15).

Следующий запуск: BSL, `/time set 6000`, тот же ракурс. Нужны `[SHADOWMVP]`, `[SHADOWDIR]`,
`[SHADOWX]`, `[SHADOWGL]`.

Kill: `[SHADOWMVP] read==expected` и `[SHADOWDIR] dot≈-1` — матричные цепочки верны, причина в
шейдере пака (тогда следующий шаг — `WavingBlocks`/`WORLD_CURVATURE`/distort у BSL);
расхождение в любой строке — причина найдена.

### 2026-11-13 22:30 — точка возобновления: развёрнуты зонды compare mode (BSL)

**Развёрнут** `oculus-mc1.12.2-0.1.jar` 3 247 163 Б, SHA-256 `D6E41BD2…`, бэкап
`.bak-20261113-2228` (3 246 382 Б). В нём `cameraPositionFract/Int` (развёрнуто ранее; в клиенте
подтверждено, что не ломает, но причиной артефакта не было) и **два читающих зонда**, правок
поведения нет:
- `[SHADOWGL]` — readback `GL_TEXTURE_COMPARE_MODE`, `GL_TEXTURE_COMPARE_FUNC`, MIN/MAG и
  `isHardwareFiltered` для обеих depth-текстур, из `configureSamplingSettings` (`where=configure`)
  и из `shadowMapProbe` (`where=render`);
- `[SHADOWSAMP]` — одна строка на уникальный набор объявленных теневых сэмплеров.

Контекст: пользователь сообщил, что **Complementary рендерит тени идеально, 0 ошибок**, а BSL —
«огромная тень везде» при зените. Ориентация, матрицы и инверсии помечены `DEAD`
(evidence-log 2026-11-13 22:30): Complementary делает тот же round-trip
`shadowProjectionInverse * shadowModelViewInverse` и работает. Остаётся тип сэмплера: BSL читает
`sampler2DShadow`, Complementary в composite — `sampler2D` и сравнивает глубину сам.

Следующий запуск: BSL, `/time set 6000`, постоять на месте. Нужны `[SHADOWGL]`,
`[SHADOWSAMP]`, `[SHADOWX]`, `[SHADOWMAP]`. Kill: `cmpMode=34894` при `hwf=true` — сравнение
включено, гипотеза опровергнута; `cmpMode=0` — причина найдена.

### 2026-11-13 21:15 — точка возобновления: собран `cameraPositionFract`, НЕ развёрнут

**Собрано, на диск не выложено.** `build/libs/oculus-mc1.12.2-0.1.jar` 3 246 382 Б,
13.11 21:14; `compileJava` + `reobfJar` — BUILD SUCCESSFUL. В нём: `cameraPositionInt`,
`cameraPositionFract`, `previousCameraPositionInt`, `previousCameraPositionFract` по образцу
Oculus 1.20.1 (`uniforms/CameraUniforms.java`). Статус `compiled only`, в клиенте не проверено.
Развёрнут по-прежнему HEAD `5bff904ba` (3 245 270 Б).

Почему: Mellow v3.5 под `#ifdef IS_IRIS` квантует позицию перед выборкой тени через
`cameraPositionFract`, а порт этот юниформ не выдавал — GL читал 0, и вся выборка смещалась на
`fract(cameraPosition)` (до блока, плавно при движении). Карта и матрицы при этом верны — V-02
`verified 2026-11-12`. Подробности и kill-условие — `evidence-log.md`, запись 2026-11-13 21:15.

Следующий запуск: Mellow (`PIXELATED_SHADOWS=true`, `SHADOW_FILTER=0`, `DYNAMIC_SHADOWS=true`),
проверить, что тени прилегают к поверхностям и не плавают при ходьбе. Если смещение осталось —
гипотеза опровергнута, дальше смотреть `get_shadow_dynamic`/`compute_bias`, а не юниформы.

**В рабочем дереве также лежат незакоммиченные near/far-правки** (`ShadowMatrices`,
`PackShadowDirectives`, `ShadowRenderer`, `MatrixUniforms`). Вычислением проверено: они
геометрически эквивалентны старым (слэб тот же, −100 переехал из modelview в near plane),
визуального эффекта не дают; ценность только в парсинге `shadowNearPlane`/`shadowFarPlane`.
Не развёрнуты, в клиенте не проверялись.

Открытые факты из лога 13.11 20:36–20:50 (сессия на развёрнутом HEAD): 0 исключений; две
`ERROR` — `Invalid alpha test directive for gbuffers_skytextured/skybasic: false` (Mellow);
один `[GLCHK] post-terrain-layer err=1280` сразу после загрузки Aurora (GL_INVALID_ENUM,
единственный за сессию) — не локализован. Камера в сессии не вращалась (166 одинаковых
`[SHADOWX]`/`[PREVMAT]`, `equal=true`), поэтому данные о повороте эта сессия не даёт.

### 2026-11-13 — точка возобновления, читать первым

**Состояние на диске.** Развёрнут `oculus-mc1.12.2-0.1.jar` 3 241 443 Б,
SHA-256 `4E4E6067…`, бэкап `.bak-20261112-1916`. В нём: на время shadow pass
сохраняется и выключается `Minecraft.renderChunksMany`, в `restoreGlState()`
возвращается; для паков без `shadow.culling=true` включён distance-only
фрустум. Лог 12.11 19:19–19:45 это подтверждает: `[CULL] frustum=…BoxCullingFrustum`,
`[CHUNKGRAPH] shadow visible=239` при `main visible=3864` (6% ≈ доля радиуса 96 при
текущем render distance). Визуально пользователем ещё **не подтверждено**.

**Развёрнут фикс Complementary** — `oculus-mc1.12.2-0.1.jar` 3 245 270 Б,
SHA-256 `204831B8…`, бэкап предыдущего
`oculus-mc1.12.2-0.1.jar.bak-20261113-1811` (3 241 443 Б, `4E4E6067…`).
`clean compileJava` и `reobfJar` (checkstyle) — `BUILD SUCCESSFUL`.

**`verified 2026-11-13` для Complementary Unbound r5.2.2** (лог 18:12:58–18:16:58,
холодный старт): 18:15:26 `Using shaderpack: ComplementaryUnbound_r5.2.2.zip`,
в ту же секунду ровно одна строка `[OPTION-GATE] ignoring stored value for
COLORED_LIGHTING: …`, 18:15:28 `Installed shader pipeline:
DeferredWorldRenderingPipeline`; за сессию 0 × `Failed to compile COMPUTE shader`,
0 × `Failed to create shader rendering pipeline`, 0 × `error C1503`,
0 × `voxel_sampler`. `Restored default Sodium shader pipeline` трижды и все —
штатные (перед установкой пака, при переключении на BSL, при выходе из мира).
**Reimagined r5.5.1 в этой сессии не включался**, его статус — `unverified`.

Изменён **один** файл:
`src/main/java/net/coderbot/iris/shaderpack/option/ShaderPackOptions.java` —
`findUnsupportedFeatureBranchLines`, `declaredOptionName`, `classifyIf`,
`isUnsupportedFeature`; при отбросе печатается
`[OPTION-GATE] ignoring stored value for <имя>: …`. `OptionAnnotatedSource`
откатан в исходное состояние (нового конструктора там нет). Попутно: `clean`
затирает собранный патченный MC, поэтому полный цикл стоил ~2.5 мин только на
`decompileSrgJar`/`patchDecompiledJar` (525 патчей) + `compilePatchedMcJava`; для
одной правки разумнее `compileJava` без `clean`, если `:compileJava` не UP-TO-DATE.

Что проверять в клиенте: `[OPTION-GATE] ignoring stored value for COLORED_LIGHTING`
ровно один раз на Unbound (у Reimagined 512, у тестового пака ещё и
`PUDDLE_VOXELIZATION=false`), нет `Failed to compile COMPUTE shader`, нет
`Failed to create shader rendering pipeline`, нет `Restored default Sodium shader
pipeline`. Ожидаемо: colored lighting в Complementary **не** появится — `CUSTOM_IMAGES`
не реализован (backlog B-04), пак должен просто рендериться со своим fallback 0.

#### Почему Complementary показывал ваниль — причина найдена (verified по логу)

Цепочка (все звенья проверены по логу 12.11 и по распакованному паку):

1. `ComplementaryUnbound_r5.2.2.zip` / `ComplementaryReimagined_r5.5.1.zip` объявляют
   `iris.features.optional = CUSTOM_IMAGES` (`shaders/shaders.properties:126`).
2. В порте `FeatureFlags` — только `SEPARATE_HARDWARE_SAMPLERS`, `PER_BUFFER_BLENDING`,
   `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT`, `UNKNOWN`; `CUSTOM_IMAGES` нет, поэтому
   `ShaderPack.java:179` отбрасывает флаг и `IRIS_FEATURE_CUSTOM_IMAGES` не определяется.
3. Из-за этого в `shaders/lib/common.glsl:30`
   `#if defined IRIS_FEATURE_CUSTOM_IMAGES && SHADOW_QUALITY > -1` идёт в `#else`,
   и `COLORED_LIGHTING` компилируется в 0. Значит `#if COLORED_LIGHTING > 0` в
   `lib/uniforms.glsl:122` выбрасывает `uniform usampler3D voxel_sampler;` (строка 123).
4. Но сохранённое значение пользователя `COLORED_LIGHTING=384`
   (`G:\…\shaderpacks\ComplementaryUnbound_r5.2.2.zip.txt`) всё равно подавалось
   в `PropertiesPreprocessor` как макрос (он перебирает опции, а не значения).
   Поэтому `#if COLORED_LIGHTING == 0` в `shaders.properties:103` было ложным и
   `program.world0/shadowcomp.enabled=false` не подставлялось.
5. `shadowcomp.csh` компилировался с `COLORED_LIGHTING=0`, но с телом
   `texelFetch(voxel_sampler, …)` (`program/shadowcomp.glsl:88`), и падал:
   `0(1446) : error C1503: undefined variable "voxel_sampler"` (для Reimagined — 0(1522)).
   Стек: `ShadowCompositeRenderer.createComputes` (`:307|310`) →
   `ProgramBuilder.beginCompute` (`:73`) → `Iris.createPipeline`.
   `Failed to create shader rendering pipeline` → `Restored default Sodium shader pipeline`
   → полностью ванильная картинка. Повторы: 19:23:17, 19:23:34, 19:23:41, 19:23:46,
   19:24:14, 19:25:27, 19:25:30, 19:33:38, 19:33:44.
6. `Failed to compile COMPUTE shader for program shadowcomp.csh` — всегда, первый
   `[PACK-REJECTED]`/fallback тут не при чём; это не отказ пака по фичам, а именно
   компиляция.

**Что делает фикс.** Для опций, объявленных в ветке, которая заведомо мертва из-за
неподдерживаемого `IRIS_FEATURE_*`, отбрасывается **сохранённое пользователем
значение**; сама опция остаётся в `OptionSet`, потому что её имя есть в
`screen.PERFORMANCE_SETTINGS`, а `OptionMenuElement.create` (`:44`) кидает
`IllegalArgumentException` на неизвестный элемент и роняет загрузку пака.
`MutableOptionValues` строится из отфильтрованной карты значений, поэтому
`COLORED_LIGHTING` остаётся на дефолте 0: `shaders.properties` получает макрос
`COLORED_LIGHTING 0` (`#if … == 0` истинно → shadowcomp выключен), GLSL видит тот же
0 из `#else`. Дефолт именно 0, потому что в `lib/common.glsl` определений два —
мёртвое `:31` (с диапазоном `//[128 … 512]`) и живое `:42`, и оба задают `0`;
проверено по распакованному r5.2.2. Это сознательное отличие от Iris/Oculus: там `CUSTOM_IMAGES`
поддерживается (`FeatureFlags.java:14` в современном Oculus), поэтому такой
ситуации не возникает. Правило намеренно консервативное: `||`, `#elif` и отрицания
не считаются доказанно мёртвыми — значение не теряется из-за догадки.

#### Порядок действий следующему агенту

Сборка и деплой этого среза **уже сделаны** (см. выше: `204831B8…`, бэкап
`.bak-20261113-1811`). Unbound проверен в клиенте, осталось Reimagined.

1. Загрузить **Complementary Reimagined r5.5.1** и через `log-probe` проверить те
   же четыре факта: ровно одна строка
   `[OPTION-GATE] ignoring stored value for COLORED_LIGHTING: …`, `Installed shader
   pipeline: DeferredWorldRenderingPipeline`, ноль `Failed to compile COMPUTE
   shader`, ноль `Failed to create shader rendering pipeline`. У Reimagined
   сохранено `COLORED_LIGHTING=512`; других гейтуемых имён в его `.zip.txt` нет.
   Если `[OPTION-GATE]` нет — правило не сработало: проверить, что скан видит
   `#if defined IRIS_FEATURE_CUSTOM_IMAGES` в `/lib/common.glsl` и что
   `declaredOptionName` вытащил имя из строки 31.
2. Только после этого браться за `shadow.culling = reversed` (ниже): оно меняет
   содержимое теневой карты и спутает атрибуцию, если делать одновременно.
3. Если правится ещё один файл — `.\gradlew.bat compileJava` (без `clean`), затем
   `.\gradlew.bat reobfJar` и деплой **только** `build\libs\oculus-mc1.12.2-0.1.jar`
   с бэкапом `<имя>.bak-yyyyMMdd-HHmm`. Никогда не деплоить `-all` и `-dev`.
   `clean` нужен только если есть подозрение на устаревший демон; он затирает
   патченный MC и стоит несколько минут на `decompileSrgJar`/`patchDecompiledJar`.

#### Следующая задача: `shadow.culling = reversed` (parity-разрыв, не сделано)

В логе 21 раз: `Unexpected value for boolean key shadow.culling in shaders.properties:
got reversed, but expected either true or false` (первый — 19:19:17). Mellow пишет
`shadow.culling = reversed`, когда включён colored lighting. Современный Oculus это
поддерживает:

- `ShaderProperties.java:179-189` — отдельный разбор трёх строк:
  `false → ShadowCullState.DISTANCE`, `true → ADVANCED`, `reversed → REVERSED`.
- `ShadowCullState.java:3-8` — четыре значения: `DEFAULT, ADVANCED, REVERSED, DISTANCE`.
- `PackShadowDirectives.java:92,281` — поле и геттер этого типа.
- `ShadowRenderer.createShadowFrustum` (`:296-343`) — для `REVERSED` строит
  `ReversedAdvancedShadowCullingFrustum` (`:25-48`: сначала `distanceCuller`,
  затем «коробка снаружи → видима»), в F3 строка `Reversed Frustum Culling enabled`.

В порте `PackShadowDirectives.cullingState` и `ShadowRenderer.packCullingState` —
`OptionalBoolean`, значение `reversed` теряется. План: завести enum
`net.coderbot.iris.shaderpack.ShadowCullState` (или в `shaderpack.properties`),
перевести разбор и `PackShadowDirectives`/`ShadowRenderer` на него, добавить
`ReversedAdvancedShadowCullingFrustum` по современному коду. Заодно вернуть
**advanced culling как DEFAULT**: зависимость карты от поворота камеры давал
`renderChunksMany`, а не advanced-фрустум, поэтому distance-only fallback —
временный, не паритет.

#### Третья задача: «глобальная тень не следует за солнцем/луной» (`unverified`)

Скриншоты последней сессии агенту недоступны (в контексте только пометки
«Attached image/jpeg»), поэтому нужны три факта от пользователя одним сообщением:
(а) направление тени на земле совпадает с положением солнца в небе;
(б) тень полосатая/блочная или сплошная; (в) это тень на поверхности или
затемнение всего кадра.

Что уже измерено и не подозревается (лог 12.11, BSL 19:44):
`[SHADOWX] hpl=256 res=2048 sun=-40 ang=0.1664→0.1702` (угол растёт со временем),
`mv3==glMv3`, `pj==glPj`; `[SHADOWMAP] occluded=3196120/4194304 (76.2%)
min=0.3951 max=0.5306 above06=0 below04=15689 glErr=0`.
DEAD: пустая карта, неверный диапазон глубины, расхождение uniform-матрицы с
матрицей растеризации, зависимость содержимого карты от поворота камеры (после
`renderChunksMany`). Остаются выборка/фильтр пака и история кадров; новый зонд
ставить только после ответа на (а)–(в), иначе это гадание.

#### Что не делать

- Не править zip-паки; пользователь меняет только настройки в игре.
- Не читать `latest.log` напрямую — только `log-probe`.
- Не деплоить `-all`/`-dev`; не выбирать jar по маске.
- Не воскрешать DEAD-гипотезы без нового доказательства.
- В рабочем дереве ещё висят TEMPORARY-зонды: `[SHADOWX]`, `[SHADOWMAP]`,
  `[PREVMAT]`, `[HAND-PRE]`, `[HAND]`, `[HANDFINAL]`, `[DEPTH]`,
  `[SHADOW-ENTITY-CTX]`, `[TERRAIN FB]`, `[READBACK]`, `[GLCHK]`, `[CULL]`,
  `[CHUNKGRAPH]`, `[SKYPATH]`, `[SUNPATH]`, `[SUN]` — уборка отдельным проходом,
  не вместе с фиксом.


### 2026-11-12 14:18 — задеплоен срез: SOE-цикл разорван, BIOME_*/CAT_* в выражениях

Развёрнут `oculus-mc1.12.2-0.1.jar` 3 239 484 Б, SHA-256 `6B56DEE1…`, бэкап
`.bak-20261112-1418`; `clean compileJava` + `reobfJar` (checkstyle) зелёные.
Ниже — `compiled only` + deployed; в клиенте `unverified`.

Что в этом jar сверх прошлого деплоя (`C772208C…`, 3 239 488 Б):
- **`IrisLogging`**: набор перегрузок как в современном Oculus; `warn(Object...)` удалён.
  Раньше каждый параметризованный WARN печатал `[Ljava.lang.Object;@hash` — из-за этого
  сообщения об отказе пака в логе выглядели отсутствующими.
- **Отложенный экран ошибки**: `Iris` больше не вызывает `Minecraft.displayGuiScreen`
  синхронно из catch по `UnsupportedFeaturesException`, а ставит задачу через
  `Minecraft.addScheduledTask`. Это разрывает цикл `onGuiClosed -> applyChanges ->
  setShadersEnabledAndApply(true) -> reload`, дававший 144 итерации и `StackOverflowError`
  в `isValidShaderpack`.
- **`PropertiesPreprocessor.preprocessExpression`**: значение `variable.*` / `uniform.*`
  из `shaders.properties` раскрывается макросами окружения перед парсингом выражения.
  Файл в целом по-прежнему идёт через `#warning IRIS_PASSTHROUGH`.

Проверить следующим запуском (холодный вход -> смена пака на `RenderPearl v2.8.0-beta.4.zip`
-> затем BSL / Aurora / Mellow / Pastel):
1. Нет `StackOverflowError` и нет рекурсивного reload; при паке с неподдерживаемой фичей
   экран ошибки показывается один раз, пак остаётся выключенным, ZIP закрыт.
2. В логе есть `[PACK-REJECTED]` с настоящим именем пака и списком фич (если пак отвергнут),
   а не `[Ljava.lang.Object;@`.
3. Пропали 10 прежних `Failed to resolve uniform`: `BIOME_PALE_GARDEN`, `BIOME_SWAMP`,
   `BIOME_SWAMP_HILLS`, `CAT_SWAMP`, `CAT_DESERT`, `CAT_MESA`, `CAT_JUNGLE`, `CAT_ICY`,
   `CAT_EXTREME_HILLS`, `CAT_TAIGA`. Если остались — временно инструментировать
   `preprocessExpression` одним глобальным троттлированным тегом с пост-раскрытым текстом.
4. `darknessFactor`: повторные регистрации — поведение современного Oculus
   (`CustomUniforms.assignTo` + `ProgramUniforms.Builder.location`), не регрессия.

Откат: `.bak-20261112-1418` (предыдущий деплой 3 239 488 Б).

### Открытый дефект: розовая/пурпурная полоса от солнца (все паки)

Недиагностирован, код не менялся. Уже исключено: `debugTerrainView=off` в
`oculus.properties`, один `[SKYPATH]`-миксин, `IrisLogging`. В современном Oculus
`sunPathRotation` применяется внутри ванильного sky-преобразования
(`MixinLevelRenderer`, `Axis.ZP`), и ничего в sky-пути не рисует `GL_LINES`.
Перед любой правкой нужно от пользователя: (а) полоса поворачивается вместе с солнцем при
повороте камеры; (б) она в небе или на земле; (в) видна ли она с выключенными шейдерами.

### 2026-11-12 12:41 — задеплоен срез: ZIP-отказ, uniform-совместимость, shadowcomp

Развёрнут `oculus-mc1.12.2-0.1.jar` 3 236 781 Б, SHA-256 `F4C23BC7…`, бэкап
`.bak-20261112-1241`; `clean compileJava` + `reobfJar` (checkstyle) зелёные.
Всё ниже — `compiled only` + deployed, в клиенте `unverified`.

Что в этом jar сверх прошлого деплоя (3 224 042 Б):
- **XP-orb**: подготовка диспетчеров в `MixinLevelRenderer.iris$renderTerrainShadows`
  (`TileEntityRendererDispatcher.prepare` + `renderManager.cacheActiveRenderInfo`);
  TEMPORARY `[SHADOW-ENTITY-CTX]` (одно глобальное окно 5 с) всё ещё в коде.
- **ZIP-отказ**: `ShaderPack` бросает `UnsupportedFeaturesException` вместо рекурсивного
  `setShadersEnabledAndApply(false)`; `Iris` ловит после раскрутки, выключает и сохраняет
  конфиг, показывает `FeatureMissingErrorScreen`, закрывает ZIP; ранние пути отказа тоже
  закрывают ZIP.
- **`framemod8`**: хардкод-юниформ и оба шима в `ProgramUniforms` удалены.
- **`darknessFactor`**: константа `0.0F` в `generalCommonUniforms` + вход движка выражений.
- **`BiomeUniforms`**: `biome`, `biome_category`, `biome_precipitation`, `rainfall`,
  `temperature` (PER_TICK), Forge `BiomeDictionary` / `Biome.getIdForBiome`.
- **`shadowcomp`**: `ShadowCompositeRenderer` (новый), `ProgramDirectives.hasUnknownDrawBuffers()`
  с дефолтом `{0,1}`, вызов в `ShadowRenderer.renderShadows()` после restore и до
  `setRenderBuffers`, `destroy()` до `shadowRenderTargets.destroy()`.

Проверить следующим запуском (холодный вход в мир → перезаход → F3+T reload → смена пака):
1. XP-orb не падает; `[SHADOW-ENTITY-CTX]` показывает `options=null` до подготовки и непустые
   поля после (если `options` уже непустой — гипотеза жизненного цикла опровергнута).
2. В логе нет `Failed to resolve uniform` для `biome*`, `darknessFactor`, `framemod8`
   (было 107 = 93 + 3 + 11).
3. Пак с неподдерживаемой фичей: экран ошибки, ZIP закрыт, пак выключен в конфиге, нет
   рекурсивного reload и краша.
4. Complementary: shadowcomp-программы компилируются и диспатчатся (в логе не должно быть
   ошибок компиляции `shadowcomp`); Sildur's: тени без регрессии; после кадра не остаётся
   shadow-вьюпорт.

Откат: `.bak-20261112-1241` (предыдущий деплой 3 224 042 Б).


## 2026-11-12 — приоритетный план: вылет и совместимость шейдерпаков на 1.12.2

**Начать отсюда.** Этот раздел уточняет и заменяет спорные рекомендации из
`docs/plan-2026-11-11-shadow-handoff.md` и старый порядок задач в `docs/kanban.md`.
Старые документы остаются историей, а не разрешением повторять их предположения.
Номера строк ниже — ориентиры на момент аудита; искать прежде всего имя метода.
В этом срезе изменена документация, Java-код и развёрнутый jar не менялись.

### 1. Цель и критерий результата

Цель — перенести контракт шейдерного рендера Iris/Oculus на Forge 1.12.2:
те же входные данные, пространства координат, стадии, ресурсы и зависимости,
но через фактические API 1.12.2 и Relictium. Не подгонять вывод под Complementary.

Наблюдение пользователя: Complementary близок к корректному; большинство других
паков имеют многочисленные дефекты. Это не доказывает, что общий код корректен:
разные паки используют разные атрибуты, формулы, samplers, форматы и стадии.
Проверять каждый контракт на контроле Complementary и минимум одном отличающемся
паке. Не считать отсутствие ошибки компиляции доказательством воспроизведения эффекта.

Статусы: `implemented`, `partially implemented`, `parsed only`, `compiled only`,
`unverified`, `verified <дата>`, `DEAD <опровергнутое утверждение>`.
Статус относится к узкому факту: например, восстановленный перенос матрицы —
`verified 2026-11-11`, полная корректность теней — `unverified`.

### 2. Последний вылет: что найдено, чего ещё не измеряли

**verified 2026-11-12, crash-report и log-probe:**

- Последний найденный запуск: 00:08:56–00:09:25, 12 ноября.
- Пак: `Sildur's Vibrant Shaders v1.541 Extreme.zip`, загрузка 00:09:06.
- Отчёт: `G:\Minecraft\game\home\Forge 1.12.2\crash-reports\crash-2026-11-12_00.09.25-client.txt`.
- `ReportedException: Rendering entity in world`, причина `NullPointerException`.
- Корневой кадр: `RenderXPOrb.func_76986_a(SourceFile:60)`.
- Цепочка: `RenderManager.renderEntityStatic` ->
  `RenderGlobalLevelRenderer.renderEntity:93` -> `ShadowRenderer.renderEntities:494`
  -> `ShadowRenderer.renderShadows:735` -> `DeferredWorldRenderingPipeline.renderShadows:1685`.
- Объект: `minecraft:xp_orb`, ID 1498, `(3004.90, 74.00, -801.02)`.
- Предыдущий отчёт `00.08.48` содержит тот же сбой и позицию, ID 1441.
- Источник: последний report `:14,46-73`; `latest.log:4792-4814,4970`.
  Это Java-вылет, не старый parser crash 16:00 и не подтверждённое падение драйвера.
  Старый `launcher.log` и найденные `hs_err` не привязаны к этому запуску.

**verified 2026-11-12, статическое объяснение из mc-source:**

`RenderXPOrb.doRender` читает `this.renderManager.options.thirdPersonView`.
`RenderManager.options` заполняется в
`cacheActiveRenderInfo(World, FontRenderer, Entity, Entity, GameSettings, float)`.
Ваниль вызывает его из `RenderGlobal.renderEntities:589`, а не из `setupTerrain`.
В том же месте перед ним вызывается `TileEntityRendererDispatcher.instance.prepare`.

**verified 2026-11-12, текущий порт:**

`MixinLevelRenderer.iris$renderTerrainShadows:158-229` запускает тени перед
`RenderGlobal.setupTerrain`. Обновляются лишь `staticPlayerX/Y/Z` и render origin.
В исходниках порта не найден вызов `cacheActiveRenderInfo`. Поздний ванильный
`renderEntities` ещё не успел подготовить диспетчеры перед первым shadow draw.

**unverified, точное runtime-состояние:** `RenderManager.options == null` во время
первого рисования сферы. Это основной кандидат, согласованный с жизненным циклом
и стеком; отчёт значение поля не содержит. MCP line 58 и runtime `SourceFile:60`
нельзя объявлять одной строкой без сопоставления bytecode. SRG-имена метода/поля
ещё не найдены в mappings — не выводить их по шаблону.

**Следующее действие агента — только этот срез:**

1. До первого shadow entity draw проверить реальный RenderManager: `options`,
   `world`, render-view entity, playerViewX/Y и факт подготовки текущего кадра.
   Один TEMPORARY `[SHADOW-ENTITY-CTX]`, с общим ограничителем; само чтение не
   должно разыменовать null. Не использовать `renderViewEntity.rotationPitch`
   как объяснение XPOrb: ванильный RenderXPOrb этого не читает.
2. Если `options` уже non-null в воспроизведённом падающем вызове, гипотеза
   именно null options опровергнута; смотреть runtime bytecode/трансформации,
   а не добавлять вслепую защиту.
3. При подтверждении подготовить полный контекст перед тенями по ванильной схеме,
   а не только присвоить `options` и не пропускать сферы опыта.
   Подтверждённые вызовы в `RenderGlobal.renderEntities:588-603`:

   ```java
   TileEntityRendererDispatcher.instance.prepare(world, mc.getTextureManager(),
       mc.fontRenderer, mc.getRenderViewEntity(), mc.objectMouseOver, partialTicks);
   renderManager.cacheActiveRenderInfo(world, mc.fontRenderer,
       mc.getRenderViewEntity(), mc.pointedEntity, mc.gameSettings, partialTicks);
   // Затем интерполированный draw origin для entity и tile-entity renderer.
   ```

   Это проверенные аргументы-ориентиры, не патч: место вставки, ownership и
   сохранение/восстановление состояния нужно проверить в живом mixin.
   Не переносить туда `RenderGlobal.renderEntities` целиком: это повторный render.
4. Проверить billboard orientation (XPOrb/частицы), свет, partialTicks, сон,
   third-person и позиции tile entities. Решить отдельно, какие поля должны
   описывать камеру игрока, какие — световую камеру; не крутить все по одному правилу.
5. Восстанавливать временное GL/dispatcher-состояние через `finally`, где оно
   действительно временное. Не перехватывать NPE для продолжения повреждённого кадра.
6. `clean compileJava`, `reobfJar`, backup, deploy, затем холодный запуск мира
   со сферой в зоне теней. Дополнительно: повторный вход в мир, reload пака,
   переключение пака, первое/третье лицо. После игры — log-probe.

Приёмка: сферы действительно рисуются без NPE, обычный entity pass не изменён,
tile-entity контекст актуален; Complementary и Sildur's проходят эти сценарии.
Устранение вылета само по себе не доказывает устранение тёмных блоков.

### 3. Зафиксированный артефакт и состояние дерева

Рабочий каталог: `I:\MINECRAFT_MODS\Oculus-1.12_` (именно с `_`).
HEAD: `924f078c7`, checkpoint 2026-11-10. Много намеренных незакоммиченных изменений.
Не делать reset/clean рабочего дерева и не восстанавливать старые файлы целиком.

Деплой: `oculus-mc1.12.2-0.1.jar`, 3 223 346 байт, 11.11 23:41:43,
backup `.bak-20261111-2341`. SHA256 сборочного и развёрнутого jar совпал:
`825036655A1B2A643436ED99C774DEE698AF65D0F3343DF9732FF687E069888C`.
Этот же артефакт падает на XPOrb; сборка без ошибок не делает его безопасным в клиенте.
Последние срезы использовали incremental compile; следующая поставка обязательно
через `clean compileJava`, как требует AGENTS.md.

Ранее подтверждено:

- `PoseStack.Pose.pose()` возвращает копию. Из-за мутаций копии терялись
  `translate(0,0,-100)` и grid snap; исправлены stack-level translate/setIdentity.
- Offline `ShadowMatrices$Tests` сообщил четыре passed; это четыре тестовых случая,
  не доказательство всех пространств координат. Проверять текст результата:
  старый main тестов печатает failed, но не обязан возвращать ненулевой exit code.
- В 65 SHADOWX samples перенос стал ненулевым, z около -100, выбранные компоненты
  CPU-матрицы и GL stack совпали. В последнем падающем запуске это также видно.
- `createPerspectiveMatrix` m33=1 заменён на 0; legacy perspective path проверен
  offline, его визуальное поведение на паке с shadowFov остаётся `unverified`.
- Expression engine запускает разрешение custom uniforms; его upload/lifecycle
  для всех программ/compute/Sodium после optimise ещё не доказан целиком.

### 4. Исправления старого плана: не передавать следующему агенту ложные основания

1. **SHADOWX не снимает все вопросы о матрицах.** Он проектирует синтетический
   camera-relative `(0,0,0)`, а не живую вершину блока. `uvCam~0.5` сам по себе
   не доказывает правильный origin геометрии. `mv3==glMv3` — сравнение трёх чисел,
   не GL-readback uniforms конкретной программы. Нужны реальные vertices/offsets,
   P/MV/inverses, projection capture time, distortion и depth. Поэтому прежние
   широкие DEAD про «любые ошибки matrix/anchoring» сужены явно; подтверждённый
   PoseStack-copy дефект и его исправление не пересматриваются.
2. **Тёмные одинаковые блоки — симптом, не диагноз acne.** Проверить normal,
   vertex color, AO, lightmap, material ID, атлас/PBR, теневой коэффициент и postprocess.
   Не начинать с постоянного polygon offset или повышения resolution.
3. **hpl не равен глубине фрустума.** ShadowDistance задаёт XY half-plane;
   near/far задают Z. `hpl=110` при far=256 не доказывает ошибку bias.
   Shadow directives бывают GLSL const, а не только строки shaders.properties:
   отсутствие shadowDistance в properties не означает потерянную настройку.
4. **Старый depth-зонд неверен как предписание.** Ступни/камера не обязаны лежать
   на видимой поверхности; реальный shader меняет XY и Z, вводит bias, waves,
   иногда pixelation. `P*S` без этих операций нельзя напрямую сравнивать с texel.
   `glGetTexImage` читает уровень текстуры, не прямоугольник 1x1; выделение буфера
   на один texel для полного уровня недопустимо. Выбирать проверенный LWJGL2 путь
   безопасного полного readback или depth-FBO + readPixels региона, сохраняя state.
5. **Raw depth и comparison sampler — разные контракты.** Неверный compare mode
   для sampler2DShadow не гарантирует «жёсткие, но корректные тени»; результаты
   невалидны. Сверять тип sampler и эффективные sampler-object/texture settings.
   Совпадение фильтров с декларациями ещё не снимает transform/depth/binding вопросы.
6. **darknessFactor не относится к BiomeUniforms.** Из прежних 107 предупреждений:
   93 biome/weather, 3 darknessFactor, 11 framemod8. Точное число разных паков
   не выводить из числа строк «Starting resolving»; были повторные загрузки.
7. **Не чинить неисполняемый mixin как причину картинки.** `MixinModelViewBobbing`
   ранее документирован незарегистрированным (evidence-log, запись около :458).
   Copy-trap в нём не доказывает runtime-дефект. Сначала конфиг, target и факт apply.
8. **shadowcomp не равен shadow.csh.** В прочитанном modern Oculus
   `ShadowRenderer.renderShadows:567` вызывает shadow-composite после геометрии.
   Kanban B-03 «поставить рядом с pre-shadow compute» не использовать.
9. **setup/begin/end не исключать только из-за отсутствия в 1.16.5.** Для паритета
   современных паков исследовать их lifecycle в modern Iris/Oculus. Отсутствующая
   интеграция DH/Voxy и отсутствующая GL-стадия — разные категории ограничений.
10. **HIGHER_SHADOWCOLOR не переводить как shadowcolor16f.** Проверить точный
    смысл флага по современному источнику, число color targets и limits драйвера;
    не смешивать количество буферов с точностью формата.
11. **Поиск API 1.12.2:** действуют `Biome`/`BiomeProvider`, не старые
    `BiomeGenBase`/`WorldChunkManager`. Числовые biome ID между версиями не равны.
12. Строка старого плана о «clean Stopping в 23:51» была сильнее полученного
    отчёта: тот сообщал, что файл ещё дописывается. Не распространять это на
    последующие запуски; теперь есть два доказанных crash-report.

### 5. Откуда брать знания — разделять поведение, реализацию и API

| Вопрос | Источник и делегирование | Что записать |
| --- | --- | --- |
| Что уже проверено/опровергнуто? | `port-docs`: evidence-log + handoff; kanban/parity matrix как индекс | Дату, узкую область вывода, старые противоречия |
| Каков контракт эффекта современного пака? | `iris-ref`: локальные `Iris` и `Oculus` 1.20+ | Реальное поведение и использованный commit/tree; не называть checkout последним релизом без проверки |
| Как реализован механизм на Forge? | `iris-ref`: `I:\MINECRAFT_MODS\Oculus` | Порядок стадий, ownership, callbacks, resources, reset/reload; не копировать newer API |
| Что унаследовано от baseline? | `iris-ref`: `Oculus_forked_1_12\Oculus-1.16.5` | Отличия от modern, а не запрет на новые функции |
| Как именно рисует terrain 1.12? | `iris-ref`: `Relictium`; при необходимости Sodium/Embeddium как сравнительный источник | Vertex ABI, camera-relative offsets, buffer ownership, применённые hooks |
| Какие методы/поля/сигнатуры реально есть? | `mc-source`: локальный MCP/Forge 1.12.2 | Member + visibility + параметры; SRG только из mappings |
| Что реально исполнилось? | `log-probe`: latest/debug/crash, launcher при проверенной дате | Run identity, pack/options, fatal root, scoped probes |
| Что реально компилировал GPU? | `iris-ref`: per-pack patched_shaders + исходный архив пака | Финальный source после всех transformations, hash/options/mtime/provenance |

Пути:

- Port: `I:\MINECRAFT_MODS\Oculus-1.12_`.
- Modern Oculus: `I:\MINECRAFT_MODS\Oculus\src\main\java\net\irisshaders\iris`.
- Modern Iris: `I:\MINECRAFT_MODS\Iris` (source root найти, не предполагать одинаковый).
- Baseline: `I:\MINECRAFT_MODS\Oculus_forked_1_12\Oculus-1.16.5` существует;
  временный `%TEMP%\opencode\iris-upstream` мог исчезнуть.
- MCP: `I:\MINECRAFT_MODS\Relictium\build\rfg\minecraft-src\java\net\minecraft\`.
- Packs: `I:\MINECRAFT_MODS\Shaders_examples`; конкретный архив в игровом shaderpacks
  может отличаться — имя каталога не заменяет hash/version/options.
- Patched GLSL: `G:\Minecraft\game\home\Forge 1.12.2\patched_shaders\`.
- Logs/crashes: `G:\Minecraft\game\home\Forge 1.12.2\logs\` и `crash-reports\`.

Для неизвестного GL-контракта сначала локальная реализация/LWJGL2, затем
официальная Khronos specification/reference. Переписка и комментарий «PERMANENT»
описывают историю, но не заменяют измерение; не отменять их без новой проверки.

### 6. Карта адаптации 1.20+ -> 1.12.2

| Современный механизм | Реальность 1.12.2 | Типичный дефект при механическом переносе |
| --- | --- | --- |
| RenderSystem/PoseStack/camera dispatcher | GL compatibility stack, EntityRenderer/RenderGlobal, ранняя подготовка диспетчеров | XPOrb NPE, прошлый camera context, матрица другого прохода |
| JOML mutable view | Несколько wrappers/repack/vendored JOML; pose() может копировать | Потерянные translate/reset/normal updates |
| DSA state assumptions | В этом порте DSA fallback bind-then-operate, оставляет объект bound | Tracked/raw FBO и texture divergence, запись не в тот attachment |
| Modern sampler slots | 1.12 atlas=0, lightmap=1, не 2 | Неверная lightmap, тёмные блоки, wrong texture class |
| Modern vertex format | Relictium ABI, strides/offsets, packed normals/lightmap/material attrs | Per-block darkening, полосы, неверные IDs/alpha/normal |
| Depth attachment как sampleable texture | Main framebuffer depth — renderbuffer; port owns textures/copies | Пустой/старый depthtex, hand/water/fog artifacts |
| Порядок hand/translucent | 1.12 рука позднее translucent; нужны осмысленные copies | Полупрозрачная/чёрная рука, fog поверх held item |
| Modern registries/biome data/effects | Forge Biome registry, BiomeProvider, часть эффектов отсутствует | Неверные biome comparisons, сломанные expressions |
| Modern stages/images/SSBO | GL backend может поддержать, но нужны Java8/LWJGL2 и lifecycle | Parsed-only graph, нули/stale voxel buffers |

Не отвергать compute/images только потому, что vanilla запрашивает GL 2.1:
на этом клиенте возможен compatibility context 4.6. Проверять реальные capabilities,
limits, функции LWJGL2 и полноту реализации. Не рекламировать флаг на основании
одного extension string. Константы/overloads уточнять, не переносить unit/enum наугад.

### 7. Приоритет R-1: разложить «случайно тёмные одинаковые блоки» по слагаемым

Связь с историей: parity `D8` (это НЕ kanban `D-08` viewport scale), S-1/S-2 старого плана.
Статус причины: `unverified`. Не списывать массовые артефакты на качество 1024.

**Воспроизводимая сцена:** плоская площадка одинакового материала и ориентации,
вертикальная стенка и один столб для предсказуемой тени. Отдельно снег/полублоки.
Одинаковый resource pack, время 4000, погода, render distance, FOV и profile.
Зафиксировать две соседние поверхности: светлую и необоснованно тёмную.

**Диагностическое разделение, не набор исправлений:**

1. Выбрать финальный active program/пак и подтвердить, что debug output действительно
   попал в живой main. Старый normals probe ищет `gl_FragData[0] = color`, тогда как
   Sildur's сохраняет `cAlbedo`: отсутствие/неверный anchor уже встречались.
2. В воспроизводимой локальной debug-копии по одному наблюдать:
   raw albedo; vertex color/alpha; unpacked normal и длину; lightmap UV/value;
   AO; direct-light dot product; shadow factor; результат до/после composite.
   Для production GLSL никаких постоянных подмен: debug output временный,
   с доказательством активной программы и restore после теста.
3. Если пятнистость есть до применения shadow factor, первыми исследуются
   vertex writer -> VAO -> transformed shader, normal/TBN, color/AO/lightmap/material.
   Если её нет до shadow factor и она появляется после — исследуется shadow path.
   Если гбуфер чист, а final пятнистый — искать deferred/composite/temporal inputs.
4. Нейтрализация shadow term — только контролируемое диагностическое сравнение,
   без смены compile branch, layout или остальных настроек. Исчезновение дефекта
   локализует ветвь, но не доказывает конкретно bias. Не оставлять такой bypass.
5. Для одинаковых верхних граней normals должны быть согласованы; color/lightmap/AO
   должны отличаться лишь в объяснимых местах. Проверить signed/unsigned/normalized
   атрибуты, stride, offsets, lightmap scale, winding, indices и разные chunk layers.
6. `oldLighting`/`separateAo` проследить от properties до живого writer: парсер
   сам по себе не исключает двойное затенение (AO уже в RGB плюс AO в shader).
   Проверить реально применённые sodium mixins, а не только наличие класса.
7. Контроль: тот же контракт на Complementary и Sildur's; дополнительный BSL/Mellow.
   Не сравнивать «одинаковую яркость» разных художественных паков, сравнивать
   правильные входы и отсутствие случайных различий одинаковых поверхностей.

Приёмка R-1: локализован первый этап появления дефекта, названы измеренный
неверный вход/операция и потребитель. Изменение имеет проверку, которая не просто
осветляет всё изображение. Тёмная сторона/реальная тень и AO должны сохраниться.

### 8. Приоритет R-2: единый контракт матриц и теневых выборок, не только SHADOWX

Проверить по каждому пути: Sodium solid/cutout/translucent/shadow; vanilla entities,
tile entities, hand, particles; полноэкранная reconstruction.

- Указать координаты на каждой границе: block-local -> chunk offset ->
  world/eye-relative -> view -> clip -> distorted shadow coordinate -> texture UV/depth.
- Проверить точку отсчёта Y: `CameraUniforms.getUnshiftedCameraPosition` добавляет
  eyeHeight, а terrain/entity origin получают интерполированную позицию сущности.
  Это статическое различие, не доказанный баг: view matrix может компенсировать
  его. Проверить один известный world point end-to-end, не добавлять eyeHeight дважды.
- Проверить `gbufferModelView/Projection` capture на HEAD и перед setupTerrain,
  момент `customUniforms.update`, PER_FRAME cache и previous matrices. Наличие
  previous uniforms уже установлено; повторное предположение «их нет» не нужно.
- Проверить активный program при upload, фактические 16 значений всех matrices,
  `P*P_inverse`/`MV*MV_inverse`, finite values, текущий render phase и frame ID.
  Выборочное чтение translation column не заменяет эти проверки.
- `IrisChunkProgram.setup:89-103` сейчас выбирает gbufferModelView для
  `iris_ModelViewMatrix`/`iris_NormalMatrix` без SHADOW ветки. А combined MVP
  на shadow пути получается отдельно из Pshadow*S. Это риск для потребителей
  explicit modelview/normal, не основание менять всё вслепую.
- Ограничивающее доказательство: сохранённый Sildur's
  `103_shadow_sodium.vsh:32-39` использует combined MVP, делает XY distortion и
  `position.z /= 6.0`; `iris_ModelViewMatrix` в нём не используется. Следовательно,
  изменение этого неиспользуемого uniform не исправит shadow position этого дампа.
- Complementary `107_shadow_sodium.vsh:428-445`: inverse shadow reconstruction,
  waves, forward shadow transform, XY distortion, Z *= 0.2. Поэтому аналитический
  CPU depth без GLSL distortion/Z-scale для этих паков — неправильный прибор.
  Дампы прочитаны по per-pack provenance, свежесть для последнего запуска ещё
  требуется подтвердить. Изучить также принимающий shadow sample fragment shader.
- `IrisChunkProgramOverrides:77-85` имеет PERMANENT `GBUFFER_SOLID` exact-string
  FORKCLIP. Он исправлял измеренный total clip. Не удалять и не распространять
  на shadow/translucent автоматически. Зафиксировать где замена срабатывает,
  не теряет ли displacement; универсализацию делать отдельно с regression control.

**Самплеры:** связать uniform name/type -> unit -> texture ID -> attachment ->
effective min/mag/wrap/compare -> образец shader. Проверить `shadowtex0/1`, raw/HW
aliases, depth-copy до translucent, DEPTH внутренний формат/реальную точность,
политику compare для sampler2D и sampler2DShadow, sampler objects, если применяются.
Unit 4 в setup — временный unit конфигурации, не доказательство unit выборки shader.

**Только после локализации на shadow path:** сравнить depth на известной видимой
поверхности и правильном distorted UV, включая pack bias и depth scaling.
Если есть настоящий blocker ближе к свету, меньший depth законен. Не принимать
разницу depths за acne без геометрической проверки. Не назначать polygon offset,
depth range или near/far произвольно ради исчезновения рисунка.

Приёмка R-2: один и тот же world point даёт согласованные coordinate chains в
shadow writer и receiver; тени столба привязаны к миру при ходьбе/повороте/смене
времени, нет новых утечек света. Отдельно проверить отсутствие кастеров за камерой,
visibility/frustum/culling и entity shadows, если артефакт зависит от угла взгляда.

### 9. Приоритет R-3: Photon, render-target graph и GL-state ownership

Симптом: несколько уменьшенных/повторённых видов сцены. Причина `unverified`;
не объявлять заранее только размером texture, wrap mode или отсутствием теней.

1. Выписать разрешённые после options/preprocessor `size.buffer.*`, `scale.*`,
   enabled passes, DRAWBUFFERS/RENDERTARGETS и flips. Повторные строки в исходном
   properties могут находиться под `#if`: не трактовать как все активные сразу.
2. Для каждого активного pass: входной texture ID/размер/mip; выходной attachment,
   framebuffer, viewport/scissor; draw buffers, program; read/write side ping-pong;
   clear/mipmap/barrier, порядок исполнения. Найти первый pass с неверным изображением.
3. Проверить absolute и relative dimensions, reload и resize окна. Различать
   число colortex и лимит draw buffers: множество targets не означает множество
   одновременных MRT attachments. Checked FBO completeness не доказывает правильную
   семантику attachment/viewport.
4. В bind-then-operate fallback сопоставить tracked/raw GL state до и после
   texture/FBO creation, resize, copy, mipmap. Проверка должна сама сохранять state.
   Существование DSA-like метода не означает, что он не меняет binding.
5. Не лечить forced clamp, удалением composite или понижением profile. Если
   повреждён промежуточный packed atlas, layout может быть намеренным; проверять
   consumer, а не считать любой tile arrangement ошибкой.

Приёмка: корректен граф и вывод после resize, reload и обратного переключения
с Complementary; конечный кадр не содержит повторённых видов; нет feedback reads
из attachment, который одновременно перезаписывается без разрешённого механизма.

### 10. Приоритет R-4: униформы, expression engine и данные мира

**framemod8:** подтверждён конфликт legacy builtin int с pack-defined custom
uniform. Сверить modern Oculus `SystemTimeUniforms`, `CustomUniforms.assignTo`,
`ProgramUniforms` и убрать именно конфликт вместе с type-promotion shims, если
они действительно больше не нужны. Принять int/float объявления по контракту
пака. Проверка: значение меняется по кадрам, нужный program получает upload;
отсутствие warning само по себе недостаточно.

**BiomeUniforms:** переносить semantics, а не современные registry IDs.
Подтверждённые MCP 1.12 API: `net.minecraft.world.biome.Biome`, `BiomeProvider`,
`World.getBiome(BlockPos)`, `Biome.getIdForBiome(Biome)`,
`Biome.getTemperature(BlockPos)`, `getRainfall()`. Что именно возвращать в shader,
включая категории/precipitation/modded biomes, определить по modern reference.
Реестровый ID 1.12 не равен условному modern ID пака. `BIOME_*` может приходить
из macros/preprocessor: проследить источник констант, не изобретать IDs/сентинелы.
Отсутствующий биом не подменять случайным существующим.

**darknessFactor/darknessLightFactor:** отдельная ветвь `CommonUniforms`, а не biome.
В 1.12 нет современного эффекта darkness: выбрать и документировать соответствие
по доступным эффектам/отсутствию эффекта; не добавлять произвольную заглушку ради
подавления warning. Осмысленный neutral value возможен только при установленной
семантике отсутствующего эффекта и проверке потребителей.

**Полный lifecycle custom uniforms:** parse -> resolve -> dependencies -> assign
before program build -> map holder to pass -> frame update -> push after use ->
optimise -> destroy/reload. Отдельно проверить программы Sodium, созданные после
optimise: custom uniform, используемый только terrain, не должен исчезать.
Факт, что Oculus вызывает optimise в похожем месте, не доказывает одинаковую
временную последовательность объектов в нашем порте.

Приёмка: важные expressions разрешаются и дают проверенные значения в активной
программе; Mellow day/night, E-LITE time/light mix, biome/weather переходы,
terrain-only custom uniform и reload проверены, без дублирования legacy inputs.

### 11. Приоритет R-5: современные возможности — перенос графа, не только парсера

Связь с kanban:

| Карточка | Установленный разрыв / статус | Что агент обязан перенести и проверить |
| --- | --- | --- |
| B-01/B-02 | Robustness directive parser, `unverified` текущий результат | Valid/invalid fixtures, spaces, empty tokens, bounds; не считать главным лечением визуальных дефектов |
| B-03 | shadowcomp источники `parsed only`, потребитель не найден | Modern ShadowCompositeRenderer lifecycle после shadow geometry, graphics+compute passes, ordering, flips, mipmaps, barriers, destruction; не подмена pre-shadow shadow.csh |
| B-04 | image.* parser/creation gap, `partially implemented` image infrastructure | Точная грамматика modern reference, formats/sizes/type, creation/upload/clear, ownership, binding, resize/destroy, error path |
| B-05 | RawData paths не соединены, `partially implemented` texture support | 1D/2D/3D formats, byte counts, unpack alignment/type, dynamic resolution при наличии; не только принять строку |
| B-06 | Программы/маршрутизация `partially implemented` | Настоящие 1.12 hooks для translucent blocks/entities/particles, fallback/inputs и порядок; одного ProgramId мало |
| B-07 | SSBO `unverified` реализация, в аудите отсутствует | Declaration -> allocation/binding/clear/upload -> barriers -> resize/reload/free; это не только glBufferSubData |
| B-08 | Расширения/16-bit/subgroup `unverified` поддержка | Real caps+limits, exact reference requirements, compiler/runtime semantics; не рекламировать недоступное |
| B-09 | Feature flags `partially implemented` | Флаг true только после всей реализации; HIGHER_SHADOWCOLOR, SSBO, CUSTOM_IMAGES, separate hardware samplers не путать |
| B-10 | image3D часть B-04/B-03, `partially implemented` | Layered binding по dimension/type, доступ к нужным слоям, producer/consumer барьер; blanket layered=false не переносить на 3D |

Дополнительный backlog вне прежнего «out of scope»: `setup`, `begin`, `end`
и соответствующие compute/graphics entry points, насколько они есть в выбранном
modern reference. Записать точное время выполнения: init/resize/frame start/frame
end, зависимости ресурсов. Не делать вызов «в похожем месте». Если конкретный
stage в одном референсе отсутствует — проверить другой и указать расхождение.

Для B-03 точный прочитанный ориентир: modern Oculus
`shadows/ShadowRenderer.java:567` вызывает `compositeRenderer.renderAll()` после
shadow geometry; `ShadowCompositeRenderer.renderAll:183-246` включает compute
barriers, fullscreen passes и cleanup. Не переносить туда размеры главного target
или barrier mask без проверки фактического producer/consumer нашего графа.

B-03/B-04 зависимы для voxel/floodfill эффекта, но внедрять их можно отдельными
проверяемыми срезами. Не объявлять coloured lighting проверенным после одного
dispatch или выделения пустой image. Нужен ненулевой осмысленный output и его
видимое влияние у consumer. Флаг enable с пустым ресурсом — ложная совместимость.

### 12. Приоритет R-6: оставшиеся реальные сценарии, не забытые ради теней

- **P-01 hand NaN:** проверять конкретный Unbound gbuffer/pass и shader inputs.
  Предыдущие DEAD о destination NaN и fullscreen depth scoped; не повторять
  те же эксперименты, но не объявлять все NaN навсегда исключёнными.
- **P-03 hand/translucency/depth, вода/лава/лёд:** сопоставить время depthtex0/1/2
  copies с hand depth compression и фактическим consumer. `copyPostHandDepth`
  — адаптация 1.12 порядка, а не автоматически нарушение upstream.
- **Held block/Pastel, атлас/PBR:** program/FBO/atlas unit0/lightmap unit1,
  normal/specular defaults, blend/alpha, material/block IDs на реальной draw call.
- **BSL/Sildur's mob shadows disappear at angles:** frustum/visibility/origin и
  подготовка сущностей отдельно от filtering; нет данных, чтобы закрыть это R-2.
- **E-LITE/Aurora/Sundial:** time inputs, draw-buffer directives, raw noise/lookup
  textures и compute имена по настоящим pack sources, не по семейному сходству.
- **RenderPearl/Shrimple ZIP lifetime:** ClosedFileSystemException в
  IdMap.readProperties подтверждён. Сам факт exception не локализует close owner.
  Проверить open/close/cache owner при первичной загрузке, error recovery, toggle,
  повторном выборе того же ZIP; не лечить вечным удержанием открытых FS.
- **Код на stub targets:** сверить каждый подозрительный mixin с configs/plugins,
  MCP/SRG target и apply. «Класс с нужным именем есть» не значит живой hook.

Parity `D1..D14` и kanban `D-01..D-18` — разные пространства ID. Исторические
random shading, moonlight leak, volumetrics, wireframe, disappearing mob shadows
нужно вести как симптомы со статусом `unverified`, а не терять за parser backlog.
Не повторять устаревшее «Pastel/BSL mostly correct» вопреки наблюдениям пользователя.

### 13. План следующих срезов и условия перехода

| Очередь | Срез | Гипотеза / основание | Условие остановки/приёмки |
| --- | --- | --- | --- |
| 0 | XPOrb lifecycle (§2) | Shadow entities рисуются до normal dispatcher preparation | Если options non-null в падающей точке — пересмотреть exact dereference; иначе полная подготовка и холодный запуск со сферой |
| 1 | R-1: найти первое неверное слагаемое цвета | Ошибка может быть до shadow sample | Выбран live shader; показан первый повреждённый input/output, не просто dark screenshot |
| 2 | R-2 или R-3 по локализованному пути | Transform/sampler/depth либо render-target graph | Измерен нарушенный контракт; одна адаптация, две pack-проверки |
| 3 | R-4 по потребностям воспроизведения | Missing input/framemod8/optimise могут ломать конкретный путь | Значение и GPU upload проверены, а не только исчез warning |
| 4 | B-04/B-05 и lifecycle B-03/modern stages | Реальные resource/stage gaps по pack feature graph | Producer пишет корректные данные, consumer использует их, cleanup/reload проходят |
| 5 | B-06/B-07/B-08/B-09/B-10 и R-6 | Расширение совместимости без ломания основы | По-функциональные regression tests и честная capability matrix |

Это порядок по риску и наблюдаемому нарушению, не «самые короткие карточки первыми».
Если текущий дефект зависит от отсутствующей image/униформы, соответствующий
подпункт R-4/R-5 становится его предпосылкой. Один срез — одна причинная проверка.
Аудит независимого источника можно делегировать параллельно; смешанные изменения
в одном тестовом jar лишают запуск различающей силы.

### 14. Протокол доказательства и сборки

Перед каждым срезом записать: symptom -> hypothesis -> наблюдение, которое её
опровергнет -> reference mechanism -> 1.12 adaptation -> regression risk.
Один глобальный `lastLogTime` примерно 5 с для нового диагностического прохода;
не per-program/per-slot. Новые probes TEMPORARY + квадратный тег + cleanup entry.
Не читать glGetError везде: он потребляет состояние и легко создаёт ложную
привязку к следующей строке. Не переоткрывать старое «1282 причина всех артефактов»;
новую ошибку привязывать к конкретной операции и run.

Для пробника заранее проверить buffer size/position/limit, текущий program/FBO,
тип sampler и формат. Неуспешная выборка тега сначала проверяет сам пробник.
`[SHADOWX]` сохранить до измерения полной цепочки или удалить отдельным cleanup
срезом; его существование не заменяет shader-visible readback.

Минимальные runtime scenarios:

1. Холодный вход к XPOrb/entity/tile-entity; повторный вход и shader reload.
2. Sildur's + плоская площадка одинаковых блоков, столб и снег; stand/walk/rotate.
3. Complementary Reimagined/Unbound как контроль, **не** единственный acceptance.
4. Mellow/BSL для отличающейся lighting/depth формы; Photon для размера targets.
5. FOV, resize, pack A -> B -> A, время 4000 и ночь, изменение погоды,
   рука/вода/лава/лёд по затронутому контракту. Заморозить время для spatial теста.

На каждый прогон: jar SHA256, git revision/dirty state, pack archive/version/options,
resource pack, GL vendor/version/caps, сцена/время, log boundaries, shader-dump
provenance. Сравнивать нельзя случайные снимки разных профилей или старые dumps.
Современный клиент полезен как поведенческий контроль; прямое pixel equality
между 1.12 и 1.20 не требовать из-за различий мира/блоков/API.

Java 8 Zulu `N:\Programs\Java_8_ZULU`, `org.gradle.jvmargs` сохраняет UTF-8:

```powershell
$env:JAVA_HOME = 'N:\Programs\Java_8_ZULU'
.\gradlew.bat clean compileJava
# продолжать ТОЛЬКО при успешном завершении
.\gradlew.bat reobfJar
# затем точный reobf jar, backup .bak-yyyyMMdd-HHmm, hash compare
```

Деплоить только `oculus-mc1.12.2-0.1.jar` и при реальном изменении Relictium
только `relictium-1.2.0.jar`, не `-all`/`-dev`. Не копировать jar после упавшей
сборки. Не завершать все Java-процессы вслепую; проверить game JVM/lock сначала.
После deploy-and-play — обязательно log-probe. Проверять отсутствие регрессии
на реальном shaderpack, а не только compileJava.

### 15. Точное поручение следующему агенту

Начни с §2: докажи контекст RenderManager на первом shadow draw XPOrb, затем
адаптируй ванильную подготовку диспетчеров к раннему теневому проходу и проверь
холодный вход/reload. Не пропускай сущность и не подавляй исключение.

После этого локализуй затемнение одинаковых блоков через R-1, используя actual
patched GLSL и GPU-входы двух паков. Не ставь polygon offset по картинке и не
объявляй shadow math/GL state целиком исключёнными по SHADOWX. Не удаляй FORKCLIP
без отдельного двустороннего теста и сохранения исправленного coordinate contract.

На выход каждого среза: точные файлы/методы reference и port, один доказанный
разрыв, минимальная адаптация 1.12, результат сборки, hash деплоя, run evidence,
узкий статус и следующий тест. Обновлять только evidence-log и agent-handoff;
другие старые документы читать как индекс, с поправками этого раздела.

---

## Исторические записи — читать с поправками раздела 2026-11-12

Архив: старые секции (до 2026-09-22) — docs/archive/agent-handoff-full-20260924.md. Ниже — только последние 3 дня.

## 2026-09-23 22:10 — точка возобновления

**Развёрнуто**: build 22:03:56 (jar 3029154), config-GUI + новый зонд solid.

**Корневая находка этого среза**: все предыдущие normals/FINALVIEW-зонды были
no-op — анкор стоял ВНУТРИ DoLighting() (void), 
eturn выходил только из неё,
после чего main() перезаписывал gl_FragData[0] = color (pack :336). Поэтому
«вижу active в логе, но разницы нет». Теперь анкор на финальном сторе в main().

**Вторая находка**: «столпы» = block selection outline. EntityRenderer.renderWorldPass`nрисует террейн (1381-1387), потом drawSelectionBox (1415) fixed-function'ом без своего
шейдера. Если gbuffers_terrain ещё забинжен / g-buffer FBO — цель, контур уходит в
г-буферы и композит его размазывает. Объясняет и «большой квадрат», и «плоскость с
радиальным градиентом».

**Мёртвые микшины (compiled only)**: LevelRenderer.java в дереве — 52-строчный стаб.
sky/MixinLevelRenderer_SunMoonToggle, abulous/MixinDisableFabulousGraphics бьют по
нему. antastic/MixinLevelRenderer пустой.

**Что проверить следующим запуском — DECISIVE**:
1. Рестарт игры (новый jar).
2. Mod List → oculus → Config → Terrain Debug: **solid** → Apply & Reload.
3. Скрин мира.
   - Террейн стал **маджентовым** → фрагменты доходят, композит показывает →
     пайплайн исправен, баг внутри DoLighting (нормали/свет). Дальше — чинить
     юниформы света/нормали.
   - Террейн остался **невидимым** → фрагменты не доходят до видимой цели →
     баг в FBO/бленде/композите, и чинить DoLighting бессмысленно. Тогда —
     смотреть end(BlockRenderPass) (Program.unbind, но FBO не восстанавливается?)
     и почему drawSelectionBox рисует в г-буфер.

**Режим 
ormals** оставлен: после solid даёт ответ «живы ли нормали».

**Unverified**: всё, что в клиенте не проверено этим запуском. Build зелёный,
3 предсуществующих варнинга.


## 2026-09-23 23:07 — DECISIVE данные из лога 22:20 (сборка 22:03)

**Readback текущей сборки** (пак Sildur's, debugTerrainView=solid):
- after-terrain colortex0 MAIN ground at 1280,1029 = **0,0,0,1**
- after-terrain depthtex0 center = **1.0**
- after-sky depthtex0 center = **1.0**

depth=1.0 в точке земли = геометрия террейна **НЕ растеризована вообще**.
Это не «тьма», это «фрагментов нет». Гипотеза «DoLighting считает ноль» НЕ объясняет
depth=1.0 (при discard/тьме depth всё равно пишется).

**Аномалия [TERRAIN FB]**: drawFb=65 attachedTex=62==colortex0Main (норм), но
параллельно drawFb=70 **attachedTex=94**, хотя colortex0Main=62, Alt=63. Текстура 94 —
не Main и не Alt. Возможно, leak/чужой FBO в момент terrain-draw.

**Зонд solid был pack-dependent** (анкор `gl_FragData[0] = color;` — это строка из
Complementary). Поэтому на Sildur's/BSL логировал NOT FOUND и ничего не подменял:
22:16:02 Complementary active / 22:16:37 BSL not found / 22:16:48 Reimagined active /
22:16:55 Sildur's not found. Исправлено: solid теперь вставляет константу в START
main() через регекс `void\\s+main\\s*\\(...\\)\\s*\\{` — pack-independent.

**Развёрнуто**: build 23:06:06 (jar 3029265) с pack-independent solid.

**Следующий запуск — DECISIVE**:
1. Рестарт. Config уже debugTerrainView=solid. Зайти в мир на **Complementary**
   (там анкор работает точно) И на Sildur's.
2. Скрин мира на каждом.
   - Террейн **маджентовый** → фрагменты доходят, pipeline жив, баг в шейдере/свете
     → тогда depth=1.0 был артефактом зонда (точка читалась до draw) или
     конкретного пака.
   - Террейн **невидимый** → фрагменты не растеризуются → копать VertexBuffer/
     VAO/draw-call:.MultidrawChunkRenderBackend.render, XHFPModelVertexBufferWriter,
     и аномалию drawFb=70/attachedTex=94.

**Не забыть**: для точного ответа добавить readback depth ПОСЛЕ terrain-pass в ground
точке + счётчик draw-call'ов на тек. сборке (DRAWPROG/TERRAIN PROG — старые пробы,
в тек. jar их нет).


## 2026-09-24 21:30 — DECISIVE несоответствие программ в draw

**Ключевая находка этого среза.** Relictium уже имеет draw-time зонд `[ATLAS BIND]`
(в `MultidrawChunkRenderBackend.iris\`, 5-секундный throttle):

` [ATLAS BIND] prog=32 sampler=NOT FOUND depthTest=true depthWrite=1 vao=1
  attribs(pos/col/tex/nrm/moff/ent/mid)=0/1/2/-1/4/8/ ``n
А override-программа, которую создаёт и выставляет наш миксин —
`[TERRAIN PROG] pass=SOLID override=...@2c6512a8 handle=17`.

**Несоответствие:** в момент multidraw забинжена программа **32**, а не override **17**.
Дополнительно `sampler=NOT FOUND` (нет texture/tex/gtexture) и `nrm=-1` (нет атрибута
нормалей) — для Iris-программы невозможно. Вывод: **draw идёт мимо override'а**.

Это согласуется со всем: depthtex0=1.0 (геометрия не растеризуется в g-buffer),
террейн невидим, магента не появляется.

**Архитектура (изучена):**
- `MixinChunkRenderShaderBackend.iris\` (HEAD begin(pass)) →
  `getProgramOverride` → `this.activeProgram = this.override` (17)
- затем `ChunkRenderShaderBackend.begin(pass)` (Relictium:94-108) вызывает
  `pipeline.begin(pass)` → наш `DeferredWorldRenderingPipeline.begin` →
  `matchPass()`; и в конце блока делает `activeProgram.bind() + setup()`
- `Pass.use()` (DeferredWorldRenderingPipeline:1485) биндит FBO, но НЕ биндит
  программу (guard на :1503 `if (!sodiumTerrainRendering && program != null)`),
  т.к. программу должен забиндить chunk backend

**Гипотеза (НЕ убита):** между `iris\` и multidraw программу переподбинживает
кто-то другой. `matchPass` возвращает gbuffer-pass, и если guard на :591 падает
(`!isRenderingWorld || isRenderingFullScreenPass || isPostChain || !isMainBound`),
программа не сменится; а если `Pass.use()` где-то всё же вызовет `program.use()`
(обход guard'а) — встанет gbuffers-программа, у которой фиксированные атрибуты не
совпадают с XHFP, и `nrm=-1`.

**Старый зонд [SYNC DEBUG] был сломан ограничением**: `syncCallCount < 20` — первые 20
синхов это всё sky/clouds, terrain-синхи никогда не логировались (`sodiumTerrain=true`
ни разу не появилось). Исправлено: лимит 400 + новый `[SYNC TERRAIN]`/`[MATCH TERRAIN]`
логирует только `sodiumTerrainRendering==true`.

**Compile error исправлен**: LWJGL 2.9.4 не имеет `GL20.glGetInteger`; заменил на
`GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)` и `GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)`.

**Развёрнуто**: build 21:28:43 (jar 3029867) с новыми зондами:
- `[TERRAIN DRAW]` — GL state в iris\ (после draw-call'ов террейна)
- `[SYNC TERRAIN]` / `[MATCH TERRAIN]` — syncProgram/matchPass под terrain

**Что проверить следующим запуском (DECISIVE):**
1. Рестарт. Зайти в мир на Complementary. Скрин + лог.
2. Смотреть в логе ВМЕСТЕ: `[TERRAIN PROG]` (17), `[MATCH TERRAIN]` (выбранный
   gbuffer-pass), `[TERRAIN DRAW]` (фактическая программа в GL), `[ATLAS BIND]`
   (программа в момент multidraw).
   - Если `[TERRAIN DRAW]` и `[ATLAS BIND]` показывают **32** при `[TERRAIN PROG]`=17 →
     override переподбинживается между begin и draw → искать glUseProgram между ними.
   - Если `[TERRAIN DRAW]`=17, а `[ATLAS BIND]`=32 → переподbind случается внутри
     render() (MultidrawChunkRenderBackend), до multidraw.
   - Если `[MATCH TERRAIN]` matchedPass=null → matchPass падает по guard'у на :591 →
     программа вообще не выбирается для terrain.
3. `sampler=NOT FOUND` и `nrm=-1` — отдельно: если при 32 в GL, то это атрибуты
   ВАНИЛЬНОЙ chunk-программы (Relictium `chunk_gl20`), а не Iris. Тогда гипотеза:
   `activeProgram.bind()` в Relictium:104 перетирает override, т.к. наш миксин
   ставит activeProgram ДО вызова pipeline.begin(), а Relictium биндит ПОСЛЕ — и если
   override к тому моменту обнулён, биндится ванильная программа. Проверить
   `getProgramOverride` на возврат null.

**Не забыть**: `[ATLAS BIND]` — зонд из Relictium (грязное дерево), не наш.


## 2026-09-24 21:55 — вердикт сессии 21:28 (скриншоты 21:38-21:41): тракт цел, зонды частично врали

**Следующий запуск:** 1) перенести `[TERRAIN DRAW]` на HEAD `end()` (5 мин, иначе
всегда prog=0); 2) счётчик draw-call/батчей — только в дереве Relictium (грязное,
чужой дебаг) → спросить юзера перед правкой; 3) вопрос юзеру: куда смотрела камера
в скриншотах 21:38-21:41 + повторный скрин строго вниз на `solid`.

Скриншоты ассистенту НЕ видны (модель не принимает изображения) — работать по логам
и словам юзера. `[SYNC TERRAIN]` grep-ить без закрывающей скобки (`SYNC TERRAIN`
а не `\[SYNC TERRAIN\]` — там `[SYNC TERRAIN #N]`).


## 2026-09-24 22:05 — поправка контекста: зрение работает через файлы

Утверждение «скриншоты ассистенту НЕ видны» (21:55) — НЕВЕРНО. Проверено:
read-инструмент на PNG с диска возвращает изображение, модель его видит
(тест: screenshots/2026-08-05_23.19.59.png — чёрный экран + хотбар + строка
про переключение пака, всё различимо). НЕ доходят только вложения чата.

Протокол скриншотов: F2 в игре сохраняет в `G:\Minecraft\game\home\
`Forge 1.12.2\screenshots\` — дальше анализ через read по абсолютному пути.
Свежих скринов 21:38-21:41 на диске НЕТ (в папке только августовские) —
нужны файлы, чат-вложения не читаются.


## 2026-09-24 22:12 — точка возобновления: solid при включённом виде не виден ни в одном паке
- Развёрнуто: билд 21:28:43 (solid/normals/GUI). Конфиг: debugTerrainView=solid. В игре проверено 22:10-22:11 на 4 паках: solid НЕ виден.
- Следующий запуск: (1) скрин строго вниз себе под ноги на solid — маджента = растеризация жива, копай composite/copy; нет = clipped/empty, копай матрицы/проход; (2) добавить phase-тег в ATLAS BIND и TERRAIN DRAW пересобрать.
- Открытый вопрос: строка DEBUGVIEW 'active on GBUFFER_SOLID' печатается до или после успешной инъекции (проверить код)? Если до — solid мог не попасть в main() этих паков.


## 2026-09-24 22:15 — вопрос DEBUGVIEW закрыт: инъекция реально прошла
- IrisChunkProgramOverrides.java:133-136: строка 'solid view active' печатается ТОЛЬКО внутри if (mainMatcher.find()), ветка else — warn 'main() not found'. В логе 22:10-22:11 warn'ов нет => маджента gl_FragData[0]+return реально вшита в начало main() скомпилированного террейн-фрагмента всех 4 паков. Ноль мадженты на экране = фрагменты не выполняются либо их вывод теряется.


## 2026-09-24 deployed 23:22 build (3030930): [TERRAIN MAT] + throttled pass-tagged [TERRAIN DRAW]
- Что внутри: [TERRAIN MAT] pass/overrideHandle/mvT/mv0/p0/viewport/drawFb/cam (раз в 5 с, в begin); [TERRAIN DRAW] переехал на HEAD end() + pass-тег + троттлинг 5 с (спам 47k строк убит); TERRAIN PROG без изменений. Предыдущий jar (21:28:43) — .bak-20260925-1809.
- Статус: compiled only + deployed, В КЛИЕНТЕ НЕ ПРОВЕРЕНО (игра на момент деплоя работала на старом коде — нужен рестарт).
- Следующий запуск после рестарта БЕЗ спама перезагрузок: 10 с стоять, смотреть в землю; собрать [TERRAIN MAT] + [TERRAIN DRAW] + [ATLAS BIND] + [MATCH TERRAIN]. Интерпретация: mvT ~ -cam и drawFb==MAIN => матрицы/FBO sane, копать дальше; mvT identity/ноль => стек scrambled; drawFb скачет => mismatch.
- Открыто: OptiFine-Archive склонирован только в Temp (sparse 1.12.2, 19 jar C5..G6); клон в MINECRAFT_MODS заблокирован правилом (git clone требует подтверждения) — пользователь клонирует сам; декомпиляция Shaders (gbuffers modelViewMatrix) после этого.
- Форк-дифф в работе: форк грузит 5 матриц (MV/P/MVP/irisMVP/Normal), мы 2 + gbuffer через capture-цепочку; пропатченный вершинный шейдер считает gl_Position = gl_ProjectionMatrix * gbufferModelView * position (дамп 105).


## 2026-09-25 ~19:05 — точка возобновления: FORKCLIP восстановлен, билд собран, ждёт деплоя

**Корень void-террейна**: реворк DEBUGVIEW 22-24.09 уронил PERMANENT-блок FORKCLIP из IrisChunkProgramOverrides (вершинная замена клипа на u_MVP-форму форка). Без него — V-chain форма, тотальный клип с 06.09. Ветки 'stock draws'/'override не биндится' закрыты как ложные (prog=17==override, pipe=Deferred).

**Собрано**: clean compileJava reobfJar SUCCESS (2m52s), jar с FORKCLIP + BUILDSTAMP + solid + pipe-тегом лежит в build/libs. НЕ ЗАДЕПЛОЕНО — игра открыта.

**Следующий шаг**: 1) закрыть игру; 2) деплой (бэкап + копия reobf-jar); 3) рестарт, мир на Complementary, solid уже в конфиге; 4) ждать BUILDSTAMP forkclip=true + FORKCLIP replaced + мадженту на экране. Есть маджента => геометрия вернулась, возврат к охоте внутри DoLighting (TEXELVIEW-маршрут 13.09). Нет => смотреть FORKCLIP NOT FOUND (другая строка клипа у пака?).

**Открыто**: MixinLevelRenderer-tени как silent-break (ответ: нет, механизм — см. evidence; тени это освещение, solid возвращается раньше); plate/moon-quad/torch-quad привязка к ярким спрайтам; ховер-ретест; OptiFine G5 Shaders-декомпил (doLighting); уборка TEMPORARY-зондов ([TERRAIN MAT]/[TERRAIN DRAW]) после вердикта.


## 2026-09-26 ~01:35 — CHECKPOINT b2e622b7; план (magenta verified, деплой 1:28:19 в игре)

**Что зафиксировано коммитом**: terrain renders (FORKCLIP), hover-alpha fix, GUI layout bridge, uniform parity (in*/sunPathRotation/shadowDistance/shadowMapResolution), noise+custom LINEAR, sun/moon-тоггл. Дерево чистое (1 мусорный лог вне коммита).

**План (порядок важен):**
1. Шум: глянуть аврору/облака на деплое 1:28:19 — гладкие (LINEAR пак-шума взялся) или всё ещё квадраты (копать UV/разрешение/другой источник).
2. Выключить solid (GUI Terrain Debug → off + Apply & Reload): текстура = террейн готов, дальше свет/тени/объёмы; чернота = бисект DoLighting: normals → форс shadowMult=1 → lmcoord.
3. Сплит ближний-текстурный/дальний-маджента: опознать ближний путь (oneshot? свежие чанки? другой проход?).
4. Квадрат у солнца: тест LENSFLARE_I=0 силами юзера (без деплоя); затем проверка тоггла.
5. Ховер-ретест на новом билде (прицел на сундук, 10 с без перезагрузок).
6. Скрин Configure (GUI-мост).
7. Дисциплина: byte-check маркеров перед каждым деплоем; чекпоинт-коммиты; clean только для финальных сборок.


## 2026-09-26 ~19:00 — ДЕПЛОЙ guiFactory+SOLIDUMP (проверено в mods-jar)
- Игра закрыта (сессия 16:32 завершена 18:54:12 `Restored default Sodium shader pipeline`; остался зомби javaw 14624 — копию не блокирует, как и раньше 17652).
- Деплой `build/libs` → mods (бэкап `.bak-<stamp>`), byte-check ДЕПЛОЙНОГО jar: `SOLIDUMP=True`, `guiFactory(OculusGuiFactory в Iris.class)=True`.
- Что ждать после запуска: Mods → Oculus → Config (кнопка должна появиться); на каждой перезагрузке шейдеров `[SOLIDUMP]` в логе + файл `patched_shaders/9xx_debug_final_solid.fsh` (финальный solid-fsh).
- Следующий шаг: юзер грузит Sildur's (тёмный кейс) → жмёт перезагрузку → читаю 9xx-файл: маджента в настоящем main = пиксели идут мимо GBUFFER_SOLID; мадженты нет/не там = чиню якорь.
- Скриншоты 18:52-18:53 (до деплоя): Sildur's=чёрный террейн при живом небе/факеле (факел в руке освещён нормально — чернота СПЕЦИФИЧНА террейн-DoLighting), Complementary=маджента. Паттерн стабилен.


## 2026-09-27 ~01:30 — IMPORTANT b2e622b7^ (деплой PBRBIND в игре, коммит по просьбе юзера)
- Деплой с `[PBRBIND]`+guiFactory+SOLIDUMP проверен побайтово в mods-jar. Юзер пометил версию важной: небо (sun/moon), ховер-эффекты, конфиг.
- Следующий запуск: грузить Unbound, играть минуту → читать `[PBRBIND]` (первые 12): нет строк = хук биндов мёртв; curNormal=0 = holder-путь. Затем фикс.
- Открыто: белый лабиринт 01:14 (нужен режим+повторяемость), флуд 1282 (355k с 00:51), Sildur's-темнота, lens-flare тест, ховер-ретест, Configure-скрин.


## 2026-09-27 ~13:05 — IMPORTANT 84e3196d6 закоммичен, ДЕПЛОЙ 12:58:53 в mods (PBRBIND внутри)
- Вайп 12:26:04 (~600 файлов, см. evidence) пережит: 11 файлов восстановлены из b2e622b7 + 3 свежие правки, сборка зелёная, деплой проверен побайтово. Дерево == коммит (кроме tl-logger-мусора).
- Следующий запуск юзера: Unbound + минута игры → читаю `[PBRBIND]` → вердикт и фикс (хук биндов vs holder-путь).
- Вопросы юзеру висят: архив/бэкап в 12:26? синк на I:? IDE с git?; по отчёту об откатах — жду «да» на возврат GLDebug/фильтра/зондов/require.


## 2026-10-08 — captured-matrix fix собран и задеплоен (unverified, ждёт Unbound+normals)
- Что сделано: `IrisChunkProgram.setup()` использует захваченный gbuffer modelview вместо живого GL-стека; `clean compileJava` + `reobfJar` зелёные; точный reobf-jar задеплоен в mods с `.bak-yyyyMMdd-HHmm`, хэши build/mods совпали.
- Что развёрнуто: unverified fix для чёрного raw-normal на Unbound. PBR как причина этого симптома снят; матрица — ведущая гипотеза.
- Что проверить следующим запуском: Unbound + `Terrain Debug: normals` + `R`; цветные нормали = матрица была корнем; чёрный экран = матрица мертва, следующий шаг — фид `iris_Normal`/VAO.
- Deploy-правило от юзера: копировать в mods можно даже при запущенной игре, бэкап предыдущего обязателен; коммитить/спрашивать только при планировании изменений.


## 2026-10-08 ~21:34 — redeploy с [TERRAIN FEED], матрица DEAD, дерево восстановлено
- Что сделано: юзер откатил 22 вайпнутых файла к HEAD; проверено status+numstat+наличие фиксов; clean+reobf зелёные; redeploy в mods с бэкапом `.bak-20261008-2134`, хэши совпали. Зонд `[TERRAIN FEED]` внутри.
- Что развёрнуто: задеплоенный jar = HEAD (матрикс-фикс) + TERRAIN FEED probe. Вердикт матрицы: DEAD (20:26 raw-black на активном фиксе).
- Что проверить следующим запуском: рестарт игры (загрузить новый jar!) → Unbound + normals + R → строка `[TERRAIN FEED] pass override vertexType extended gbufferDet`. det~=0/NaN = captured degenerate; det~=1 + XHFP + extended=true = копать VAO/данные; vertexType!=XHFP или extended=false = чинить выбор формата.
- Открыто: источник вайпов (третий эпизод, совпал с открытием VS Code; VS Code сам файлы не пишет — проверить синк/антивирус/сетевой диск I:).


## 2026-10-10 ~18:55 — точка возобновления: Nether-фикс задеплоен, матрица verified, Sildurs разобран
- Что сделано: `rewind()`-фикс подтверждён драйвером (`[UNIFORM RB] det=1.0`, 17:40:43); Sildurs-сессия разобрана (normals на Vibrant = известный no-op по якорю, лог 17:58:38; Fancy без `gbuffers_terrain` идёт через fallback + `FORKCLIP NOT FOUND`); Nether-exit починен в `MixinMinecraft_PipelineManagement` (измерение из входящего мира, не из stale `Minecraft.world`).
- Что развёрнуто: jar с Nether-фиксом в mods (бэкап `.bak-20261010-1856`, SHA256 совпали, refmap 37546). В клиенте unverified — нужен рестарт (в 18:02:46 мир выгружен, момент удобный).
- Что проверить следующим запуском: 1) портал в ад и обратно — в логе Destroy X + Create Y напрямую, без промежуточного Create старого измерения; визуально — нет 2-секундного чужого вида; 2) Vibrant днём в той же точке (kill moon-ветки) + Complementary той же ночью (kill глобальности); 3) R в стабильном overworld — чёрный луч маяка/белое стекло остались = entity/translucent-семейство, ушли = было окно перехода.
- Открыто из 12-пунктного списка: вода-ваниль, лава-экран, skybox, volumetric, тени entity, солнце, протечки света, резкие тени, руки-полупрозрачные, мобы-fullbright, мерцание света, + уборка TEMPORARY-зондов ([TERRAIN FEED]/[UNIFORM RB]/[ATTRIB LOC]/[FORKCLIP]/[SOLIDUMP]) и stale GUI-текст.


## 2026-10-10 ~19:30 — точка возобновления: entity-фикс + тихие зонды задеплоены
- Что сделано: три обёртки фаз (ENTITIES/BLOCK_ENTITIES/HAND_SOLID — общий корень мобы-fullbright + чёрный луч + руки + белое стекло); `glDrawArrays`-хук доказанно жив (гипотеза мертва); зонды `% 30→% 600`; GUI-текст правлен.
- Что развёрнуто: jar в mods (бэкап `.bak-20261010-1929`, SHA256 совпали, refmap 38044). В клиенте unverified — нужен рестарт.
- Что проверить следующим запуском: 1) старт без миксин-краша (молчаливый провал исключён — все новые инжекты require=1); 2) мобы/луч/руки (kill выше); 3) портал туда-обратно (kill прошлого среза); 4) Vibrant днём + Complementary ночью (kill ночной черноты); 5) зайти в лаву (kill оверлея); 6) вода-Complementary вблизи.
- Открыто (зависимостями): volumetric/тени entity/мягкие тени ждут shadow terrain; солнце/skybox-протечки/мерцание — после entity- kill'а, по одному.


## 2026-10-10 ~20:10 — точка возобновления: нужен прогон с [PASS]
- Что развёрнуто: jar `.bak-20261010-2008` с зондом `[PASS]` (фаза + хендл программы на свитче, throttle 5 с на фазу).
- Что проверить следующим запуском: рестарт → минута обычной игры (рука с блоком в кадре, мобы/игрок рядом, взгляд в небо) → прислать строки `[PASS]`. Интерпретация: нет HAND_SOLID/ENTITIES/CUSTOM_SKY = обёртки не стреляют; есть со свежим хендлом = роутинг чист, копаю шейдеры (hand/water/sky); хендл совпал с террейном = matchPass не переключает.
- Гипотезы на столе: чёрное небо (sunPosition? SKY-программа?), рука-призрак (бленд в hand?), конечности (discard в entities?), ванильная вода (Water-программа не применяется?).


## 2026-10-11 ~00:25 — точка возобновления: [PASS] чист, [LIGHTMAP] задеплоен, нужен A/B прогон
- Что развёрнуто: jar `.bak-20261011-0023` ([PASS] + [LIGHTMAP], SHA совпали). Роутинг стадий доказанно чист.
- Что проверить следующим запуском: 1) строки `[LIGHTMAP]` (kill в evidence); 2) A/B: та же точка/время на Unbound vs Reimagined — небо вверх, тоннель, рука, моб. Синее небо на Reimagined = Unbound-специфичный sky-баг; чёрное везде = глобальный; 3) тоннель на Reimagined (тот же лик = общий shadow-корень).


## 2026-10-11 ~01:05 — точка возобновления: lightmap жива, reload-артефакты сняты, жду A/B
- Что проверено: `[LIGHTMAP]` жива (вердикт в evidence); сундук/игрок/вода в порядке после R (reload-артефакты, подтвердить чистой сессией); небо чёрное и после R; тоннель — направленная подпись солнца (shadow-корень подтверждён картиной).
- Что проверить следующим запуском: 1) A/B Reimagined (небо + овца + тоннель, та же точка/время) — главный сплит; 2) тоннель с выключенными шейдерами (ваниль темна = лик в pack-пути); 3) GL-биндинг lightmap-сэмплера (какой юнит/текстура реально забиндена для entity-программ).


## 2026-10-11 ~18:15 — точка возобновления: [WATER] задеплоен, A/B закрыт, в работу — вода и небо
- Что развёрнуто: jar `.bak-20261011-1811` ([PASS]+[LIGHTMAP]+[WATER], SHA совпали).
- Что проверить следующим запуском: 1) строки `[WATER]` под водой (kill в evidence); 2) небо на Reimagined вверх в чистый день (чёрное = глобальный баг подтверждён картиной); 3) GL-биндинг lightmap-сэмплера для entity-боков.


## 2026-10-11 ~19:20 — точка возобновления: FogColor-миксин зарегистрирован, нужен рестарт
- Что развёрнуто: jar `.bak-20261011-1919` (+регистрация миксина, проверена внутри jar, SHA совпали). ВАЖНО: игра сейчас запущена со старым jar — нужен полный рестарт клиента.
- Что проверить следующим запуском: 1) отсутствие миксин-краша на старте (тёмная лошадка: `@Shadow` в проде); 2) `[WATER] fogColor` ненулевой на суше; 3) hold-dive 10 с → `[WATER]` под водой (eye + туман); 4) изменилось ли чёрное небо (clear color больше не чёрный).


## 2026-10-11 ~19:45 — точка возобновления: F1/F2 в коде, СБОРКА НЕ ДЕЛАЛАСЬ (запрет юзера)
- Что сделано без сборки: F1 (unbind в destroy) + F2 (чистка всех юнитов) + вердикты (кадр1 NOTABUG, маяк known, небо verified картиной). Статус: implemented, unverified.
- Что проверить следующим запуском: 1) СОБРАТЬ (`clean compileJava`, `reobfJar`, деплой reobf с бэкапом, сверка SHA); 2) рестарт клиента; 3) тоггл выкл/вкл — kill H1 (нет вылета + нет 1282 @ Post render); 4) hold-dive 10 с → `[WATER]`; 5) вид в зенит днём.


## 2026-10-17 ~01:30 — точка возобновления: overlay-defer зарегистрирован (root cause), паритет восстановлен, jar в mods

- Что развёрнуто: reobf-jar 3042033 байт → `G:\Minecraft\game\home\Forge 1.12.2\mods\oculus-mc1.12.2-0.1.jar`, бэкап `.bak-20261017-0129`, SHA256 `89F0302EACEE...` совпали. Предыдущий деплой (регресс 2038) = этот бэкап; эталон 2156 = `.bak-20261014-2038`.
- Что сделано: найден корень мёртвого overlay-фикса (незарегистрированный `MixinScreenEffectRenderer` с `aa9cad586`); replay-флаг `PendingScreenOverlays`; паритет с ref (require=1, имена, public, тултип); полная SHA-сверка vs 2156 (13 диффов — все объяснены), refmap идентичен ref (diff 0).
- Что проверить следующим запуском (РЕСТАРТ обязателен — в клиенте предыдущий jar): 1) лава: оверлей огня ВИДЕН, двойного водного тинта нет (главный kill); 2) вода #task1: 15 с взгляд строго вниз на глубокую воду → `[READBACK]` pre/posttrans (main<notrans = копия поздняя; main==notrans = пивот на surface/composite); 3) небо #task3: диск солнца/звёзды + `[PASS]` SKY texture=false; 4) тоггл выкл/вкл шейдеров — без вылета (H1 2026-10-11).
- Открыто: #task1 (depthMask-линия DEAD — ваниль; новая гипотеза), #task2 не начат, #task3 (редиректы SUN/MOON мертвы — фикс не выбран), смазывание при движении (TAA/motion-blur подозреваемые); долг уборки: [DEPTHSTATE]+pretrans/posttrans зонды, debugPostTranslucent, [PASS]/[WATER]/[LIGHTMAP] не восстанавливать.
- Коммит этим срезом: код+docs. НЕ коммитить мусор: `buildCi.log`, `buildCi.pid`, `tl-logger*.txt`.


## 2026-10-17 ~17:05 — точка возобновления: теневой проход реализован впервые, jar в mods (compiled only)

- Что развёрнуто: reobf-jar 3045560 байт → `G:\Minecraft\game\home\Forge 1.12.2\mods\oculus-mc1.12.2-0.1.jar`, бэкап `.bak-20261017-1702` (= предыдущий деплой 01:29), SHA256 `194B1ACC...` совпали.
- Что сделано (полный разбор — evidence 2026-10-17): `getShadowModelViewProjection` (P·S вместо P-only; старый getShadowOrthoMatrix удалён), адаптер `shadows.RenderGlobalLevelRenderer`, S на GL MODELVIEW в `ShadowRenderer.setupGlState/restore`, хук драйвит `pipeline.renderShadows(adapter, null)` + refresh staticPlayer/renderPos, гейты MixinRenderGlobal на shadow-pass, guard endBatch в RenderBuffers-стабе. Зонд TEMPORARY `[SHADOW]` (5 с).
- Что проверить следующим запуском (РЕСТАРТ обязателен; пак с тенями, напр. Complementary, Shadow distance > 0):
  1) старт без краша (миксины: ничего нового не регистрировалось, но ShadowRenderer-путь исполнится впервые);
  2) `[SHADOW] pass done: be=…` — нет строк = хук мёртв; `be=never-entered` = проход вышел по distance 0 (проверить F3 «Shadow distance»); число = размер visibleBlockEntities кадра;
  3) F3 `Shadow Entities: N/M` — N ≠ 0 при стоящих рядом мобах; `Shadow Terrain` не «(unavailable)»;
  4) визуально: направленные тени от солнца (раньше светало сквозь скалы), тени сущностей; мягкость/биас — после вердикта;
  5) регрессии: небо/террейн/рука/оверлеи без изменений; тоггл шейдеров 2-3 раза без краша.
- Долг уборки (когда проход получит вердикт): зонд `[SHADOW]` в `MixinLevelRenderer` (TEMPORARY) + запись об этом здесь; [DEPTHSTATE]+pretrans/posttrans — из прошлого среза; [PASS]/[WATER]/[LIGHTMAP] не восстанавливать.
- Открыто: всё из предыдущего среза; + при первом прогоне теней смотреть 1282/краши GL; валидация `Counts` edge-кейсов адаптера (renderBlockLayer с пустым cameraEntity невозможен — setCamera первым).


## 2026-10-17 ~20:25 — краш на входе в мир чинён (мёртвый Matrix4fAccess), redeploy

- Что было: немедленный краш при загрузке мира на jar 17:02 — `ClassCastException: Matrix4f cannot be cast to Matrix4fAccess` в `ShadowRenderer:517` (первое исполнение renderShadows). Корень — никогда не зарегистрированный `MixinMatrix4f`, рассчитанный на поля обёртки, которых нет с перехода на делегат. Разбор + свип всех 110 миксинов — в evidence 2026-10-17 ~20:25.
- Что развёрнуто: jar 3045004 байт → mods, бэкап `.bak-20261017-2023`, SHA256 `1AE690E3...` совпали; byte-check: обёртка содержит `Matrix4fAccess`/`copyFromArray`. Предыдущий (крашный) jar = `.bak-20261017-2023`; рабочий откат — `.bak-20261017-1702` (overlay-срез, без теней).
- Что проверить следующим запуском (РЕСТАРТ; пак с тенями, Shadow distance > 0): 1) мир грузится без краша (главный kill фикса); 2) `[SHADOW] pass done: be=…` — нет строк = хук мёртв; `be=never-entered` = distance 0; число = visibleBlockEntities кадра; 3) F3: `Shadow Entities: N/M` N ≠ 0 у мобов, `Shadow Terrain` не «(unavailable)»; 4) тени от солнца и сущностей, без регрессий роутинга; 5) тоггл шейдеров без краша.
- Долг уборки: зонд `[SHADOW]` (TEMPORARY) + [DEPTHSTATE]+pretrans/posttrans; в evidence записан не-починенный `MixinChunkProgram` (benign) и свип незарегистрированных миксинов.


## 2026-10-17 ~21:25 — краш №2 чинён (flip вместо rewind), redeploy

- Краш 20:39:19: пустой буфер на `glMultMatrix` в моём `setupGlState` — `store()` вендорного joml пишет абсолютно и не двигает position, `flip()` обнулил limit. Фикс `flip`→`rewind` с комментарием; разбор в evidence 2026-10-17 ~21:25.
- Прогресс: проход теперь доходит до загрузки S на GL-стек (createShadowFrustum/setupRender/updateChunks теневого мира — отработали; F3-«(unavailable)» и т.п. ещё не проверялись). Не зажёгшийся `[SHADOW]` в обоих крашах = краш внутри прохода, не мёртвый хук.
- Развёрнуто: jar 3045010 байт → mods, бэкап `.bak-20261017-2120`, SHA256 `843DF2F2...` совпали; byte-check ShadowRenderer: `rewind` есть, `flip` нет. Откаты: `.bak-20261017-2120` (flip-краш), `.bak-20261017-2023` (Matrix4fAccess-краш), `.bak-20261017-1702` (без теней).
- Проверить следующим запуском (РЕСТАРТ): 1) мир грузится и мир РЕНДЕРИТСЯ без краша (главный kill); 2) `[SHADOW] pass done: be=…` (нет строк = хук мёртв; `never-entered` = distance 0; число = visibleBlockEntities); 3) F3: Shadow Entities ≠ 0, Shadow Terrain не «(unavailable)»; 4) тени террейна/сущностей; 5) регрессии роутинга/неба/руки; 6) тоггл без краша.


## 2026-10-18 ~01:00 — точка возобновления: shadow modelview грузится абсолютно (loadIdentity); краш №3 классифицирован (нативный)

- Развёрнуто: reobf-jar 3045032 Б → mods, бэкап `.bak-20261018-0044`, SHA256 `CB9853A0...` совпали; байт-чек по деплойному jar пройден (javap: loadIdentity перед multMatrix, SRG-имена сверены по mcp-srg.srg). Полный разбор — evidence 2026-10-18.
- Что сделано: `ShadowRenderer.setupGlState` — `loadIdentity()` перед `multMatrix` (S = ровно shadow modelview, без камеры, как в форке); краш №3 (hs_err_pid41072, 17.10 21:59:39) классифицирован как нативный nvoglv64/glCallList (тот же класс, что 11.10 и 15.08), не Java-краш; FBO-дисциплина теневого прохода сверена статикой (`Pass.use` per-pass, `getCondition`→SHADOW).
- Что проверить следующим запуском (РЕСТАРТ; пак с тенями, Shadow distance > 0):
  1) главный kill фикса: вращать камеру (мышью + F5 третье лицо) — тень игрока/мобов НЕ должна ездить/вращаться вместе с видом; при сомнении сравнить с `.bak-20261018-0044`;
  2) тени террейна/блочных сущностей без регрессий; небо/рука/вода как были; `[SHADOW] … err=0`;
  3) желательно (не обязательно): видео → смена pixelation of shadows второй раз (rebuild) — если краш повторится, зафиксировать hs_err файл + время (подтвердит детерминизм нативного класса);
  4) «плавающие чанки» (артефакт 21:48-49): нужен свежий скрин на диск (F2) — вложения чата не читаются; описать положение/движение камеры.
- Открыто: нативный краш (митигация не выбрана; kill H1 переоткрыт), артефакты «плавающих чанков» (не решены; подозреваемые — swap-in/out graph-состояния `MixinSodiumWorldRenderer`), «in lava» (known: fire-overlay fix compiled only; lava blur plane — ничего не записано), 1282-хроника, `[ATTRIB LOC] SHADOW iris_Normal=-1`.
- Долг уборки: [SHADOW] (TEMPORARY), [DEPTHSTATE]+pretrans/posttrans зонды; поправить неточный комментарий `MixinLevelRenderer:167-168` при следующей правке файла.


## 2026-10-18 ~15:00 — точка возобновления: #task3-фикс в коде (renderSky(FI)V), краш №4 классифицирован; сборка после 22:00

- Развёрнуто: НИЧЕГО по запрету юзера («до 22:00 не компилировать»); в mods остаётся деплой `CB9853A0...`; откат — `.bak-20261018-0044`.
- Сделано в коде (НЕ собрано): `MixinRenderGlobal_SunMoonToggle` — `method = "renderSky(FI)V"` + `opcode = Opcodes.GETSTATIC` на слайс-фронтах + `require = 1` (корень: refmap мапил голый `renderSky` в приватный func_174968_a — evidence 18.10); `MixinLevelRenderer_SunMoonToggle` — tombstone; комментарий `MixinLevelRenderer:167-168` поправлен.
- Краш №4 подтверждён без hs_err (Event Log 02:33:10: nvoglv64.dll, offset 0x15c323e; №3 — +0x15c31f4). Сессия 02:32: мир грузился, [SHADOW] шёл (be=0), 1282-флуд, обрыв; Java-исключений нет. Митигация не выбрана.
- План после 22:00: 1) `$env:JAVA_HOME="N:\Programs\Java_8_ZULU"; .\gradlew.bat clean compileJava reobfJar --no-daemon`; 2) byte-check ДО деплоя: в `vintagium.mixins.refmap.json` деплойного jar — `renderSky(FI)V` → `func_174976_a(FI)V` (и `MixinLevelRenderer_SunMoonToggle` не в json); 3) деплой reobf-jar в mods + `.bak-*` + SHA256.
- Kill следующим запуском: (a) НЕБО (#task3): диск солнца/луны виден, белого квадрата нет; (b) loadIdentity (прошлый срез): вращение камеры мышью/F5 не двигает тени сущностей; `[SHADOW] … err=0`; (c) краш-вотч: возможен повтор №4 — фиксировать время, искать hs_err (в №4 не появился).
- Состояние порта (аудит 18.10, кратко): работает — террейн (XHFP+extended, verified 08.10), тени террейна (визуально 17.10), роутинг воды (TERRAIN_TRANSLUCENT), облака-подавление; открыто — нативные краши (4 эпизода), 1282-хроника, вода-глубина (#task1), sun/moon (#task3 → фикс в коде), «плавающие чанки», лава (compiled only), motion smear, sheep-belly, `[ATTRIB LOC] SHADOW iris_Normal=-1`, #task2 (в доках без определения); мёртво/не реализовано — batching-порт (не зарегистрирован), 25 незарегистрированных миксинов (список — evidence 17.10), api-слой минимален (`net.irisshaders.api.v0`).


## 2026-10-19 ~21:00 — точка возобновления: сборка #task3 деплоилась, но падала на старте (лунный слайс, WorldClient); фикс пересобран; нативный краш №5 с hs_err

- Развёрнуто: 19.10 20:41 в mods лёг `AD6D5275…` (3043740 Б), бэкап `.bak-20261019-2041` (= `CB9853A0…`, 3045032 Б). Эта сборка НЕ ЗАПУСКАЕТСЯ: `Critical injection failure … iris$drawMoon … Scanned 0 target(s)` → стартовый краш 20:44:21 (`crash-2026-10-19_20.44.21-client.txt`).
- Причина: `RenderGlobal.world` = `WorldClient`, INVOKE owner в байткоде `WorldClient.getStarBrightness(F)F`, а `to`-якорь лунного слайса был на `World` → пустой слайс, 0 целей. Солнечный слайс корректен (draw offset 841 внутри [SUN 731, MOON 853)). Фикс: `to = GlStateManager.disableTexture2D()` (offset 1045, сразу после лунного draw 1042). Пересборка 19.10 21:43 — BUILD SUCCESSFUL; гейт пройден (refmap `disableTexture2D()V → func_179090_x()V`, `getStarBrightness`/`func_174968_a` в refmap нет); задеплоено `98D6B2A8…` (3043713 Б), бэкапы `.bak-20261019-2143` (нерабочая AD6D5275) и `.bak-20261019-2041` (рабочая CB9853A0). Эта сборка упала на запуске 19.10 21:55 (`InvalidSliceException … Range(600 -> 50)`) — см. следующий раздел.
- Краш №5 (19.10 20:41:39, старый jar): `hs_err_pid22472.log`, `nvoglv64.dll+0x15c323e` (= offset №4; у №3 — 0x15c31f4), `glCallList` ← `ModelRenderer` (модель сущности) в главном проходе через `renderEntities`; за секунду до этого reload шейдеров (20:41:34-38). Шаблон reload→краш 3/3 (#3, №4, №5); митигации нет.
- Kill следующим запуском (после деплоя исправленной сборки): (a) небо — диск солнца/луны, нет белого квадрата; (b) вращение камеры мышью/F5 не двигает тени сущностей, `[SHADOW] … err=0` до reload; (c) краш-вотч при reload — сохранить hs_err/crash-report; (d) 1282 остаётся хроническим (`[COMPOSITE]` 7/7 в №5).
- «Виден только чанк под игроком» (уточнение юзера к «floating chunks»): симптом уже записан — `architect-handoff-full.md:232-234` «при входе в мир рендерился только чанк игрока, после релоада — только геометрия перед камерой». DEAD: «срез чанков при живом свапе — искать в другом месте» (archive 2453); свапы видимости применяются (archive 2398-2452). Живые кандидаты: frame-index (architect-handoff-full.md:249-253), swap-on-transition, коллизия `shadowFrameCounter`; артефакт появляется через ~1-2 мин после reload (evidence 483). Нужны: F2-скрин на диск + описание камеры/движения/до-после reload и проверка с выключенными шейдерами.


## 2026-10-20 22:25 — точка возобновления: sun/moon переведены на ordinal-редиректы и задеплоены (`7ECF2B1B…`); ждём in-client проверку

- В `mods`: `7ECF2B1B…` (3 043 482 Б). Бэкапы: `.bak-20261020-2225` (нерабочая `98D6B2A8…` — падала на `InvalidSliceException Range(600 -> 50)`), `.bak-20261019-2041` (рабочая `CB9853A0…`).
- Почему ordinal: обе попытки слайсов провалились на этапе трансформа — `to = World.getStarBrightness` не матчился (owner `WorldClient`), `to = GlStateManager.disableTexture2D` спарился с более ранним вызовом (диапазон 600→50). Теперь `#1` = солнце, `#2` = луна, `#0` = градиент горизонта; якорей и маппингов нет.
- Проверить по порядку: (1) небо — диск солнца/луны, без белого/синего квадрата; (2) тени сущностей не ездят за камерой (мышь/F5), до reload `[SHADOW] … err=0`; (3) «только чанк под игроком» — с шейдерами и с выключенными; (4) reload последним (нативный краш 3/3), сохранить hs_err/crash-report.
- Аудит архитектуры 20.10: обхода Relictium нет (см. evidence); мёртвый `CullingDataCache`-миксин и каденция frame-counter теневого прохода — кандидаты на cleanup/проверку при «пропадающих чанках».


## 2026-10-21 19:00 — probe-билд `B2A66D97…` (raw GL state перед сущностями); ждём воспроизведение краша

- В `mods`: `B2A66D975C580D69086A53E04B4A70451C709D562549205E708B08D49F5E777A` (3 044 510 Б). Бэкапы: `.bak-20261021-1900` (= `7ECF2B1B…`, упала на краше #6), `.bak-20261020-2225` (= `98D6B2A8…`), `.bak-20261019-2041` (= рабочая `CB9853A0…`).
- Краш #6 (20.10 23:04:01): нативный `nvoglv64+0x15c31f0`, `glCallList` модели Creeper в главном проходе через Relictium-овский `renderEntities`; последовательность K (off) → R → K (on), пайплайн `Installed` 23:04:01, краш через 0–2 с. **K = toggleShaders, R = reload** (исправлено в evidence).
- Новое: change-only зонды `[ENTSTATE] main/shadow prog= vao= fbo= ab= eb= err=` (`MixinRenderGlobal.iris$beginEntities`, `RenderGlobalLevelRenderer.renderEntity`). Гипотеза: tracked-vs-raw расхождение — `endSodiumTerrainRendering` обнуляет `current` вручную, `beginPass(null)` делает early-return без `Program.unbind()`; после тоггла остаётся чужой program/VAO.
- Проверить: перезапустить игру, зайти в мир (шейдеры включены), дать 20–30 с; затем K (off) → пауза → K (on) → дождаться краха. Если краш — время + `hs_err`. Kill: `[ENTSTATE]` показывает `prog=0 vao=0` перед крашем → гипотеза DEAD.
- Заодно до краха: небо (диск солнца/луны) — #task3 всё ещё unverified in-client.


## 2026-10-21 20:01 — точка возобновления: frame теневого прохода вынесен из диапазона главного (`|0x40000000`) против `C: 1/17424`

- В `mods`: `20B0F6ACF2BFEE9A14CABE8CA3D4B0D246D3F78AA8E6BCCA243ED7C0F9431E0E` (3 044 158 Б). Бэкап `.bak-20261021-2001` (= `B2A66D97…`, probe-билд); далее `.bak-20261021-1900` (= `7ECF2B1B…`), `.bak-20261020-2225`, `.bak-20261019-2041` (= рабочая `CB9853A0…`).
- Изменено: (1) `ShadowRenderer:571` — frame теневого прохода `getFrameId() | 0x40000000`; главный pass использует `EntityRenderer.frameCount++`, оба начинались с 0, и `ChunkGraphCuller.bfsEnqueue` считал узлы теневого BFS уже посещёнными, оставляя только корень; (2) `[ENTSTATE]`-зонды удалены (VAO/буферная гипотеза DEAD: `vao=0 ab=0 eb=0`); (3) добавлен TEMPORARY-зонд `[CHUNKGRAPH]` (`MixinSodiumWorldRenderer`, окно 5 с): `shadow frame=… visible=… | main frame=… visible=… total=…`.
- Проверить следующим запуском (РЕСТАРТ, шейдеры вкл., Complementary Unbound):
  1) главный kill: мир виден весь, `C:` в F3 много больше 1 (не `1/17424`); пройти/повернуть камеру;
  2) `[CHUNKGRAPH]`: shadow frame ≥ 1073741824, main frame малый, `main visible > 1`; если `main visible` = 1 — фикс не сработал, дальше смотреть теневой граф/фрустум;
  3) небо (#task3): диск солнца/луны, без квадрата — всё ещё unverified;
  4) тени сущностей не ездят за камерой (мышь/F5), `[SHADOW] … err=0` до reload;
  5) краш-вотч: reload/K последними, сохранить hs_err/crash-report; причина нативного nvoglv64 не установлена (VAO/буферы исключены).
- Откат: `.bak-20261021-2001` (probe с `[ENTSTATE]`), старая рабочая — `.bak-20261019-2041` (`CB9853A0…`).


## 2026-10-21 21:38 — точка возобновления: теневой угол = `CelestialUniforms.getShadowAngle()`; display-list replay моделей обойдён (`980ED44D…`)

- В `mods`: `980ED44DF2D6545B4AA7789D48BF0F5B7B860A0FECD29459907517364725AE8C` (3 046 201 Б). Бэкап `.bak-20261021-2138` (= `20B0F6AC…`, frame-фикс); до него `.bak-20261021-2001` (= probe-билд `B2A66D97…`), `.bak-20261021-1900`, `.bak-20261020-2225`, рабочая `.bak-20261019-2041` (`CB9853A0…`). Refmap в jar = выход AP байт-в-байт (`8F7D2640…`).
- Изменено: (1) `ShadowRenderer.getShadowAngle()` делегирует в `CelestialUniforms.getShadowAngle()`; удалён дубль, считавший `getWorldTime()/24000` без `-0.25` — теневые матрицы были на 90° впереди uniform'а `shadowAngle`/солнца пака; (2) новый `MixinModelRenderer_ImmediateRender`: под активным пайплайном `glCallList` модели не вызывается, геометрия строится немедленно тем же `TexturedQuad.draw`. Это **митигация**, не доказанный root cause.
- Проверить следующим запуском (РЕСТАРТ; шейдеры вкл., Complementary Unbound; мир, где воспроизводился №8):
  1) **тени/солнце**: днём направление тени совпадает с солнцем (раньше было сдвинуто на 90°); проверить в полдень и ближе к закату, на мобе/игроке; сравнить с `.bak-20261021-2138`, если сомнение;
  2) **краш №8**: сначала `/time set 18000` (репро 20:46), затем K→R→K (репро №4-№7). Если краш — зафиксировать время и hs_err; критично, какой кадр в стеке: `nglCallList` (митигация не помогла → гипотеза про replay списка DEAD) или `nglDrawArrays`/`nglDrawElements` (причина в состоянии/программе);
  3) **регрессии немедленного рендера**: FPS с ~37 сущностями, рука/броня, F5 третье лицо, рамки/животные — нет ли смещений/масштаба; если FPS просел заметно, это цена митигации, записать;
  4) `[CHUNKGRAPH]`: `main visible > 1`, теневой frame ≥ 0x40000000; `[SHADOW] … err=0` до reload;
  5) **«рендер в одну сторону»/плоская половина неба** — не исправлено. Нужен свежий F2-скрин с F3, глядя в пустую сторону, плюс ответ: пустая половина — это небо/void/туман? Исчезает ли с выключенными шейдерами (K off)? Это отделит чанк-граф от состояния пайплайна;
  6) небо #task3 (диск солнца/луны) — по-прежнему unverified in-client.
- Открыто: шум/мерцание при движении (кандидат TAA; `gbufferPrevious*` в `MatrixUniforms:38` присутствует, надо проверить значения uniform'ов при движении), лава без эффектов погружения, `err=1282`, `Shadow Entities: 1/114`, tracked-vs-raw кэш FBO (`MixinGlStateManager_FramebufferBinding` vs прямые `GL30.glBindFramebuffer` — кандидат на следующую правку).
- Долг уборки: `[CHUNKGRAPH]`, `[TERRAIN FB]`, `[READBACK]`, `[COMPOSITE]` (TEMPORARY); решить судьбу immediate-render миксина (оставить как workaround или искать root cause после подтверждения).


## 2026-10-24 14:42 — точка возобновления: задеплоен `[GLCHK]`, заглушка shadow terrain заменена

- Задеплоен `oculus-mc1.12.2-0.1.jar` SHA-256 `C73F653C09ACD47D43BB826CBB92DCDC81FBCC6154903279C92E4B3CD6C18892`,
  размер `3 055 003`. Бэкап: `.bak-20261024-1442` (предыдущий `187465E9:`). `clean compileJava` +
  `reobfJar` — BUILD SUCCESSFUL.
- Что изменено:
  1. `net/coderbot/iris/debug/GlErrorProbe.java` — TEMPORARY. Дренирует ВСЕ накопленные GL-ошибки и с
     общим 5-секундным окном пишет `[GLCHK] <тег> err=<код> drained=<n>`. Пять границ:
     `pre-shadow` / `post-shadow` (`ShadowRenderer.renderShadows`), `pre-main` (после shadow+setupTerrain),
     `post-particles` (после неба, террейна, энтити и частиц), `post-world` (конец `renderWorld`).
  2. `ShadowRenderer`: `debugStringTerrain` больше не `"(unavailable)"`, а
     `<N> chunk layers` — считается по фактическим вызовам `renderChunkLayer` (3 непрозрачных + translucent).
- Что проверить следующим запуском (обязательно с `[GLCHK]`):
  1. **Источник 1282.** Правило чтения: первый тег, где `err!=0`, — стадия-виновник, потому что предыдущая
     граница уже всё выдренила. Ожидания:
     - `pre-shadow err!=0` ⇒ ошибка приходит из прошлого кадра (GUI/hand/оверлеи), не из мира;
     - `post-shadow err!=0`, `pre-shadow err=0` ⇒ теневой проход;
     - `pre-main err!=0`, `post-shadow err=0` ⇒ `setupTerrain`;
     - `post-particles err!=0`, `pre-main err=0` ⇒ террейн/энтити/частицы (сузить следующим прогоном);
     - `post-world err!=0`, `post-particles err=0` ⇒ translucent/погода/world border/hand.
  2. `Shadow Terrain: 4 chunk layers` в F3 при включённых тенях (и `0..1` + маркер `(no terrain)`,
     если пак их выключил). Если снова `(unavailable)` — значит строка не пересобралась, проверить jar.
  3. Побочно: после дренажа vanilla-флуд `1282` должен исчезнуть из лога — это ожидаемо и не значит,
     что ошибку починили.
- Не сделано и ждёт своей очереди (по одной проблеме за раз):
  1. **Частицы частично прозрачны / видны только вблизи.** Фаза PARTICLES выставляется (дескриптор
     совпал), следующий подозреваемый — состояние blend: vanilla `renderParticles` включает blend сам,
     а gbuffer-фаза должна рисоваться без него. Нужен зонд в момент отрисовки: программа, blend, depthMask.
  2. **Сундук/блочные энтити «плоские».** `gbuffers_block.vsh` использует `mc_midTexCoord`, которого в
     не-чанковых путях нет (там 0). Нужен замер атрибутов на draw блочной энтити, затем заполнение
     `mc_midTexCoord` (и `at_tangent`) для immediate/BufferBuilder-путей.
  3. **Аврора каждую ночь.** Гейт в паке: `visibility *= inSnowy; visibility -= moonPhase`. Проверить
     uniform'ы `inSnowy` и `moonPhase` в порте (`CommonUniforms`/`IrisExclusiveUniforms`).
  4. **Missing chunks в одном направлении**, верх скайбокса, чёрные мобы, тени BSL, вода/глубина Unbound —
     без изменений с прошлого среза, см. раздел 2026-10-21 выше.
- TEMPORARY-зонды в дереве: `[GLCHK]`, `[SHADOW]`, `[ENTTEX]`, `[SUNPATH]`, `[SUN]`, `[SKYPATH]`,
  `[CHUNKGRAPH]`, `[TERRAIN FB]`, `[ATLAS BIND]`, `[READBACK]`, `[COMPOSITE]`, `[FINAL]`, `[FALLING]`.
  Убирать после того, как каждая гипотеза закрыта.

## 2026-10-24 14:50 — мастер-план и уточнение по 1282

- Сводный план всех незакрытых работ вынесен в `docs/plan-2026-10-24.md` (14 пунктов, порядок,
  гипотезы, kill-критерии). Это точка «что делать дальше»; этот файл — только журнал срезов.
- Уточнение от пользователя: флуд `1282` шёл **на Unbound**, а не только на BSL. Значит гипотеза
  «ошибку оставил именно BSL при переключении» ослаблена: переключение совпало по времени, но
  источник живёт и на Unbound. Проверять через `[GLCHK]`, а не по паку.

## 2026-10-31 17:25 — полоса горизонта: маршрутизация DEAD, срез диагностический

**Развёрнуто**: `E58E0B41…B768` (3 066 768), бэкап `.bak-20261031-1725`.

**Что сделано**: исправлена маршрутизация неба — `beginLevelRendering` сбрасывает
`InputAvailability` перед horizon-боксом; в `MixinRenderGlobal_SunMoonToggle` добавлены фазы
`SUNSET` / `STARS` / `VOID` с `texture=false`, а для `callList` ordinal 3 добавлен ручной
`syncProgram()` (этот путь не проходит через `glDrawArrays`).

**Результат**: маршрутизация применилась (лог `[SYNC DEBUG]`: #2 `SKY texture=false`,
#4 `SUNSET`, #7 `STARS`, #8 `VOID`), но полоса на горизонте не изменилась ни в Unbound,
ни в Reimagined, ни в BSL ⇒ гипотеза DEAD, см. `evidence-log.md` 2026-10-31 17:25.

**Текущий срез — диагностический, это НЕ фикс**: horizon-бокс отключён (`if (false)` в
`beginLevelRendering`, помечено TEMPORARY).

**Что проверить следующим запуском** (рестарт игры обязателен — jar новый):
1. Есть ли полоса на горизонте. Исчезла ⇒ виноват наш `HorizonRenderer`; осталась ⇒ ванильная
   `glSkyList2` (y = `getHorizon()` = 63) или решение composite по depth.
2. Независимая проверка, если не сложно: посмотреть без шейдерпака — без пака horizon-бокс
   не рисуется вообще.

**Не сделано**: полоса горизонта (открыта), чёрный террейн Sildur's Extreme, производительность
Sildur's Enhanced Default Fancy.

## 2026-11-02 19:43 — найден баг дро horizon box; срез с зондами (не финальный фикс)

**Развёрнуто**: `7DBF0CDF…E572` (3 068 390), бэкап `.bak-20261102-1943`.

**Находка (verified, mc-source)**: в 1.12.2 нет VAO. `VertexBuffer.drawArrays` — это только
`glDrawArrays`, vertex pointers он не выставляет; `VertexFormat.setupBufferState` не существует.
Ваниль ставит клиентский массив руками: `RenderGlobal.renderSky` L1342-1347 —
`glEnableClientState(GL_VERTEX_ARRAY)` + `glVertexPointer(3, GL_FLOAT, 12, 0)` вокруг
`skyVBO.drawArrays(7)`; `VboRenderList.setupArrayPointers` — то же для чанков.
`HorizonRenderer.renderHorizon` этого не делал ⇒ при выключенном `GL_VERTEX_ARRAY` все вершины
приходили как `gl_Vertex (0,0,1,1)`, треугольники вырождались, бокс **не рисовал ни пикселя**.
Поэтому диагностика 2026-10-31 (`if (false)`) не изменила картинку — вывод «бокс не при чём» DEAD.

**Исправлено**: `renderHorizon` выставляет и снимает client vertex array, как ванильный небесный
VBO. Статус: **compiled only** — в клиенте не проверено.

**Что проверить следующим запуском** (рестарт обязателен — jar новый):
1. Unbound, открытый горизонт, полоса есть/нет; желательно и на закате.
2. Лог `[HSTRIP]` (кадры 600/1200/1800/2400): полоса colortex0 x=w/2, y=0.30h..0.55h, снята
   **после бокса и до ванильного неба**. Критерий: цвет в клине отличается от fog/clear ⇒ бокс
   пишет; совпадает ⇒ не пишет, копать дальше.
3. Лог `[CLEAR]`: `fullClear`, число clear-пассов, `colortex0.shouldClear`, fog. Если
   `fullClear=false` и `shouldClear=false`, colortex0 не переклиривается покадрово и клин
   навсегда остаётся цветом первого full clear — это отдельный баг, чинить после проверки бокса.
4. Риск, пока не тронутый: при **ровно сером** fog (`0<r<0.51`) `gbuffers_skybasic` отбрасывает
   фрагменты через `vanillaStars` (L157/L202) — тогда бокс исчезнет в туманную погоду.

**TEMPORARY в дереве**: `[HSTRIP]`, `[CLEAR]`, `[READBACK]`, `[GLCHK]`, `[SYNC DEBUG]`, `[BUILDSTAMP]`,
`[CULL]`, `[MDRAW]`, `[UNIFORM RB]`, `SwapDebug`, `MixinClippingHelperImpl`.

**Не сделано**: полоса горизонта (проверка этой сборки), чёрный террейн Sildur's Extreme,
производительность Sildur's Enhanced Default Fancy.

## 2026-11-02 21:02 — зонд глубины (диагностика, без изменения поведения)

**Развёрнуто**: `123A2F94…EA2A` (3 069 775), бэкап `.bak-20261102-2102`.

**Контекст**: пользователь прислал список из 13 дефектов. Пункты 1-6 — Complementary:
1 под водой не видно руки, 2 в лаве нет эффекта глубины, 3 некорректный эффект камеры,
4 у воды нет эффекта глубины сбоку, 5 volumetric light сквозь листву, 6 предмет в руке
меняет освещённость и полупрозрачный. 7-12 — BSL/Sildur's, 13 — Photon.

**Проверено по коду**:
- `HandRenderer.renderSolid/renderTranslucent` не вызываются нигде; `isHandTranslucent` всегда
  `false`. Руку рисует ваниль через `MixinItemInHandRenderer` (`beginHand()` + `HAND_SOLID`).
- `EntityRenderer.renderWorldPass` L1491 делает `GlStateManager.clear(256)` (depth) перед
  `renderHand`, без `bindFramebuffer`. Gbuffer с нашим `mainDepth` в этот момент ещё забинден
  (`Pass.stopUsing()` его не восстанавливает) ⇒ ванильный clear механически стирает
  `depthtex0` каждый кадр. **Unverified** — измеряется зондом.
- Прежний зонд глубины был недействителен (без `glReadBuffer(GL_NONE)` каждый read давал 1282),
  поэтому его вывод «depth copy correct» — **DEAD**.

**TEMPORARY зонд `[DEPTH]`** (кадры 0/600/1200/…, каждые 10 с): три строки за кадр
`pre-translucent`, `post-copy`, `pre-composite`; 64x64 блоки centre/ground/hand по
`depthtex0` и `depthtex1`; в строке `min`, число пикселей `<1.0`, `complete`, GL error,
`depthMask`, `depthTest`, `eye` (0/1/2), eyeY, pitch.

**Что сделать следующим запуском** (рестарт обязателен):
1. Complementary Unbound. Постоять на земле, смотреть чуть вниз, рука видна — ~15 с.
2. Уйти под воду, рука видна — ~15 с (интересует `eye=1`).
3. Выйти и посмотреть на воду сбоку с берега — ~15 с.
4. Если недорого — зайти в лаву ~10 с (`eye=2`).
Потом прислать только: изменилась ли полоса горизонта (этот вопрос всё ещё открыт), и если
под водой всё ещё нет руки — так и сказать.

**Что решит лог**: если `ground`/`centre` на `pre-translucent` < 1.0, а на `pre-composite`
= 1.0 (и `hand` < 1.0) — ванильный clear стирает depth, и это одна причина пунктов 1/2/4/5/6/10.
Если на `pre-translucent` тоже 1.0 — зонд недействителен, вывод не использовать.
Если `post-copy` `noTrans` пуст — сломан `copyPreTranslucentDepth` (пункт 4).

**TEMPORARY в дереве**: `[DEPTH]`, `[HSTRIP]`, `[CLEAR]`, `[READBACK]`, `[GLCHK]`, `[SYNC DEBUG]`,
`[BUILDSTAMP]`, `[CULL]`, `[MDRAW]`, `[UNIFORM RB]`, `SwapDebug`, `MixinClippingHelperImpl`.

## 2026-11-02 22:02 — задеплоен `1627B57B…`: подавлён pre-hand depth clear (depthtex0 / depthtex2)

- В `mods`: `oculus-mc1.12.2-0.1.jar` SHA-256 `1627B57B31E50872…` (3 070 308 Б). Бэкап
  `.bak-20261102-2202` (предыдущий `123A2F94…`, 3 069 775 Б).
- Изменено: `@Redirect` на `GlStateManager.clear(I)V` (`ordinal = 1`) в `renderWorldPass` — это
  `:1491 clear(256)` прямо перед `renderHand`. Когда пайплайн активен и `mask ==
  GL_DEPTH_BUFFER_BIT`, clear не выполняется, чтобы не стирать `mainDepth` (= `depthtex0`).
  Причина: `[DEPTH]` показал, что мировая глубина исчезает между `beginTranslucents` и
  `finalizeLevelRendering`, а `beginHand()` копирует уже пустой буфер в `depthtex2`.
- Лог сессии 21:34:39–22:00:06 — **до** этого деплоя (деплой 22:01:56): `[DEPTHKEEP]` отсутствует,
  `[BUILDSTAMP]` 21:35:15. Этот лог фикс не проверяет; он подтверждает лишь то, что wipe есть и в
  лаве (`eye=2`, frame=1800).
- Проверить следующим запуском (РЕСТАРТ; Complementary Unbound):
  1) **рука на суше** (пункт 6): ушли ли «полупрозрачность» и чужое освещение. Два случая: на фоне
     дали (сильный туман) и вплотную к стене. Если рука на фоне дали стала цвета тумана — глубина
     всё ещё читается не той проекцией, сообщить.
  2) Рука не должна проваливаться сквозь мир. Клип у стены ближе ~0.7 м — ожидаемо (как в Iris),
     записать, но не считать регрессией.
  3) **вода/лава** (пункты 2, 4): изменилось ли что-нибудь, особенно под водой (`eye=1`) и в лаве
     (`eye=2`).
  4) В логе ожидаются `[DEPTHKEEP] suppressed pre-hand depth clear … drawFbo=<не 0>` и на
     `[DEPTH] pre-composite` `main` centre/ground < 1.0 (раньше 1.0). Нет `[DEPTHKEEP]` — redirect
     не сработал, искать mixin-ошибку.
- Unverified: визуальный результат руки; влияние сохранённой мировой глубины на depth-test самой
  руки. Оценка: при `n = 0.05` у мира и руки глубина для одной дистанции почти совпадает
  (0.7 м → ≈0.93), клип возможен только ближе ~0.7 м.
- Открыто: 2/4 (вода/лава), 5 (листва), 7-10/12 (тени), 11 (контур), 13 (Photon), flood 1282 (296
  строк `[GLCHK] err=1282` в сессии 21:34–22:00); `centerDepthSampler.sampleCenterDepth()`
  вызывается в `finalizeLevelRendering` после руки — в Iris он сэмплится в `beginHand`, то есть
  `centerDepth` может содержать руку.

## 2026-11-03 19:49 — hand depth compression (пункт 6), точка возобновления

- Задеплоен `oculus-mc1.12.2-0.1.jar` `3F3D3F624E24B9CF` (3 072 002 Б); бэкап
  `.bak-20261103-1953` (`8250DD72E46CEB8C`, 3 071 945 Б; предыдущий `1627B57B…`, 3 070 308 Б).
  Промежуточный `8250DD72…` в клиенте не запускался: перед тестом в него добавлена защита
  `position(0).limit(16)` перед `multMatrix` (иначе `IllegalArgumentException` при `remaining() < 16`).
  Нужен перезапуск клиента.
- Сделано: `MixinEntityRenderer_HandDepth`. В `EntityRenderer.renderHand` сразу после `gluPerspective`
  проекция перестраивается как `S*P`, `S = diag(1,1,0.125)`, только при
  `WorldRenderingPipeline.isLevelRendering()`. Так делают Iris/OptiFine. Без этого:
  (а) рука проигрывает depth-test миру ближе ~0.7 м — мир виден сквозь предмет;
  (б) `gl_FragCoord.z + 0.38` в `gbuffers_hand` уходит за дальнюю плоскость, `ScreenToView` возвращает
  точку позади камеры, и освещение предмета зависит от направления взгляда.
- Проверить после перезапуска:
  1) `[DEPTH] pre-composite`: `main.hand` ≈ 0.5537 вместо 0.9294, centre/ground по-прежнему < 1.0;
  2) визуально факел в руке: уходят ли «мир сквозь предмет» и «яркость меняется при повороте»;
  3) рука под водой (`isEyeInWater=1`) и в лаве (`=2`) — не сломалась ли сильнее.
- Открыто и измерено: в пикселях руки `z0 = 0.9294 ≠ z1 = 0.9937` (после фикса ~0.5537 против 0.9937).
  `GetVolumetricLight` ограничивает марш по `depth1`, поэтому объёмный свет аддитивно ложится на руку, а
  в лаве `composite.glsl:192` при `z1 == 1.0` заменяет цвет руки на `fogColor*5`. Нужен масочный патч
  `depthtex1` в пикселях руки: `depthtex2` = pre-hand копия даёт точную маску `main < noHand`, но писать
  надо в `noTranslucents`, поэтому нужен отдельный fullscreen-проход с `gl_FragDepth`
  (`FullScreenQuadRenderer` + `ProgramBuilder`, как в `ColorSpaceFragmentConverter`).
- `[DEPTHKEEP]` подтверждён логом: 105 срабатываний, `drawFbo` 60…92 — redirect работает.
- Горизонт: пользователь подтвердил 2026-11-03, что полоса/серо-синий лист больше не проблема; вопрос
  закрыт.

## 2026-11-03 20:35 — parity-аудит против Iris (референс `I:\MINECRAFT_MODS\Iris` @ `bff1e69cb`)

- Добавлен `docs/iris-parity-matrix.md`; копия в vault — `33-Iris-Parity-Matrix.md`, ссылка с `00-Home.md`.
- Содержание: 28 реализованных направлений (A1–A28), 10 функциональных долгов (B1–B14),
  14 дефектов из списка пользователя (D1–D14), таблица N/A/modern-only (E).
- Критичные долги: **B1** custom uniforms (`uniform.<type>.<name>`, у Photon 53 директивы),
  **B2** custom images (18 директив, `imageStore` в compute), **B6** feature flags 5 из 14
  (неизвестный required-флаг = пак отвергается), **B3** SSBO, **B4** renderScale.
- Гипотеза «Photon ломается из-за неподдержанных `uniform.*`/`image.*`» записана как `unverified`
  с kill-условием: после B1+B2 симптомы (квадранты, canny, ночь днём) должны уйти.
- Статусы зафиксированы на 2026-11-03; D6 (предмет в руке) там `compiled only` до перезапуска клиента.
- Дерево чистое, commit `fd5900e5c` (hand-depth), ветка `make_working_terrain`.

## 2026-11-05 — post-hand depth copy + фикс sun-краша; точка возобновления

- **Задеплоен** (2026-11-05 19:26) `oculus-mc1.12.2-0.1.jar` SHA-256
  `891E3E801C3E11545877A8623261B92716D43C4BE5A87A56B387875D9604943E`; бэкап
  `.bak-20261105-1926` (предыдущий `3F3D3F62…`, 3 072 002 Б). Этот джар **падает** на Sundial Lite:
  в нём ещё нет фикса skip-ветки (см. ниже).
- В `RenderTargets` добавлен `copyPostHandDepth()`; в `finalizeLevelRendering()` копия вызывается
  после руки (`handDepthAvailable`, ставится в `beginHand()`). `HandDepthPatcher` удалён:
  `FullScreenQuadRenderer.begin()` выключает depth, `gl_FragDepth` не пишется.
- Причина краша `Not building!`: `Tessellator.draw()` = `finishDrawing()` + upload; skip-ветка
  `iris$drawOrSkip` вызывала `draw()` после собственного `finishDrawing()`. Исправлено: skip-ветка
  делает только `reset(); finishDrawing();`. `MixinRenderGlobal_SunMoonToggle` javadoc обновлён.
- **Собрано и задеплоено 2026-11-05 21:31**: `oculus-mc1.12.2-0.1.jar` SHA-256
  `D27CBB954D2805695C031C10525EF94BCFFFFEB8C3C2AED13550319E2685B020` (3 072 123 Б);
  бэкап `.bak-20261105-2131` (`891E3E80…`). `clean compileJava` (после сетевого сбоя и одного
  падения worker-демона) — `BUILD SUCCESSFUL`, `reobfJar` — `BUILD SUCCESSFUL`, checkstyle чист.
  В клиенте этот джар ещё не запускался.
- Затем первым делом проверить Sundial Lite: загрузка мира + переключение пака — краша быть не должно.
- Потом Complementary и `[DEPTH] pre-composite`: при `main.hand ≈ 0.5537` ждём `noTrans.hand ≈ 0.5537`
  (было 0.88–0.99). Если по-прежнему 0.9× — добавить `[HANDCOPY]`, различить «не вызвано» и «не тот буфер».
- Открыто: 2/4 (вода/лава), 5 (листва), 7/8/12 (тени), 9 (луна Sildur's), 10 (volumetric), 11 (контур),
  13 (Photon), `[GLCHK] err=1280` при загрузке пака.

## 2026-11-10 — приоритет референсов; Kanban совместимости

- **Референсы (указание пользователя, действует всегда):**
  - `I:\MINECRAFT_MODS\Iris` — самый новый Iris, **эталон поведения**;
    пакет `common\src\main\java\net\irisshaders\iris`.
  - `I:\MINECRAFT_MODS\Oculus` — самый новый Oculus, **1.20.1 / Forge 47.1.105**;
    **первое место за идеями реализации**; пакет `src\main\java\net\irisshaders\iris`.
    Опирается на новые Forge/NeoForge API — переносить механизм, а не сигнатуры:
    нужных API в 1.12.2 может не быть.
  - Baseline 1.16.5 жив: `I:\MINECRAFT_MODS\Oculus_forked_1_12\Oculus-1.16.5`
    (MC 1.16.5, Forge 36.2.29); пропала только временная копия в
    `%TEMP%\opencode\iris-upstream`.
- Создан `docs/kanban.md`: D-01…D-18 (сделано, статически проверено),
  P-01/P-02 (в работе), B-01…B-10 (бэклог от мелкого к крупному) и прогноз
  по всем 16 каталогам `I:\MINECRAFT_MODS\Shaders_examples`.
- Бинарный чекпоинт последнего рабочего джара — `.bak-20261110-1414-checkpoint`
  (3 076 592 Б, 09.11 21:46).
- Следующие карточки: B-01/B-02 (парсер директив), B-03
  (`shadowcomp.csh` не диспатчится — `getShadowCompCompute()` без вызовов),
  B-04 (`image.*`).

## 2026-11-11 — сборка задеплоена; трёхстороннее сравнение алгоритмов

**Развёрнуто:** `compileJava` 14:33:20 + `reobfJar` OK; `build\libs\oculus-mc1.12.2-0.1.jar`
(3 078 212 Б, 14:33) скопирован в `G:\Minecraft\game\home\Forge 1.12.2\mods\`, предыдущий —
`.bak-20261110-1436` (3 078 212 Б — совпадает по размеру с прошлым, это ожидаемо: изменился
только код зондов). Чекпоинт: коммит `924f078c7`, тег `checkpoint-2026-11-10`.
**В клиенте этот джар ещё не запускался.** `-all` не деплоился.

**Сравнение (только алгоритмы; 1.16.5+ API не переносятся):**
- `shadowcomp` в modern Iris **диспатчится** (`pipeline/IrisRenderingPipeline.java:461-462`,
  `shadows/ShadowCompositeRenderer.java:58,70,329`), в 1.16.5 — нет. B-03 — реальный разрыв,
  не унаследованный TODO.
- `image.*` в modern Iris парсится (`ShaderProperties.java:514-570`, `ImageInformation`, лимит 16)
  и гейтится `CUSTOM_IMAGES` (`ShaderPack.java:220`). В порте парсера нет. B-04 — реальный разрыв.
- Порядок руки: референсы рисуют solid-руку **до** `beginTranslucents()`, поэтому `depthtex1`
  уже содержит руку (Oculus 1.20.1 `MixinLevelRenderer.java:265-267`,
  `IrisRenderingPipeline.java:1040,1044-1053`). Пост-копии руки у modern Iris нет
  (`targets/RenderTargets.java:222-244`). Порт компенсирует `copyPostHandDepth()` — это адаптация
  порядка 1.12.2; implemented 2026-11-04, in-client `unverified`.
- `gbufferPrevious*` и `previousCameraPosition` в порте есть и обновляются не чаще раза на
  программу на кадр (`MatrixUniforms.java:39`, `CameraUniforms.java:28`,
  `ProgramUniforms.update()` `:199-205`) — «их нет / они двигаются чаще кадра» как причину шума
  при движении можно не проверять повторно.
- Расхождение: порт пере-захватывает матрицы на `setupTerrain` (`MixinLevelRenderer.java:171`),
  поэтому composite видит terrain-проекцию (far*sqrt2), а не основную. Референсы захватывают
  один раз за кадр. Видимость не проверена.

**Следующий прогон (один, для P-01/P-03):** Unbound с камнем в руке — постоять и повертеть,
затем Sildur's то же, Reimagined как контроль; переключить паки, чтобы дампы `patched_shaders`
накопились. Затем `log-probe`: `[DEPTH] pre-composite` (`main.hand` / `noTrans.hand`),
`[HAND-PRE]`, `[HAND]` (`c5main/c5alt`), `[HANDUNI]`, `[HANDFINAL]`, `[HANDBLEND]`, `[GLCHK]`.
Плюс уточнить у пользователя, в каких паках виден «grain» и только ли при вращении камеры.

## 2026-11-11 - custom uniform engine wired, deployed

Built and deployed: clean `compileJava` OK, `reobfJar` OK, `build\libs\oculus-mc1.12.2-0.1.jar`
(3 221 951 B, 15:57:54) copied to `G:\Minecraft\game\home\Forge 1.12.2\mods\`; previous =
`.bak-20261111-1558` (3 078 212 B). Deployed jar is the reobf one; `-all`/`-dev` untouched.

Done this slice (status: `compiled only`, in-client `unverified`):
- stages A-C custom uniform code (stareval, parsing, uniforms/custom) already compiled;
- fixed `IrisRenderSystem.getActiveUniform` length out-param so `buildUniforms()` really scans;
- `HardcodedCustomUniforms` no longer registered (newest Oculus never calls it);
- `CommonUniforms.addNonDynamicUniforms` = fixed inputs for the expression engine;
- `ShaderProperties` parses `uniform.*`/`variable.*`, `ShaderPack.customUniforms` exposed;
- pipeline / composite / final / sodium wiring as described in evidence-log 2026-11-11.

Next run: load Mellow v3.5, set time 4000, check the day sky is lit (was dark because
`nightStrength`/`dayStrength` stayed 0). `log-probe`: look for `Starting custom uniform resolving`
and for `Failed to resolve uniform` warnings naming Mellow uniforms. `biome`,
`biome_precipitation`, `BIOME_PALE_GARDEN` are expected to fail until `BiomeUniforms` is ported -
known gap, does not affect the sky test. Then E-LITE: check `world_time`/`light_mix` advance.
Kill condition: Mellow still dark at 4000 while no `Failed to resolve uniform timeAngle` /
`CustomUniforms` message is logged => expression engine is not the cause; inspect the upload path.
## 2026-11-11 - startup crash fixed, redeployed; awaiting Mellow test

Deployed: clean `compileJava` OK + `reobfJar` OK; `build\libs\oculus-mc1.12.2-0.1.jar`
(3 221 908 B, 16:18) copied to `G:\Minecraft\game\home\Forge 1.12.2\mods\`, previous =
`.bak-20261111-1618` (3 221 951 B). Reobf jar only; `-all`/`-dev` untouched.

Changed since the crash: removed the three Unicode binary-op aliases from
`net.coderbot.iris.parsing.IrisOptions` (ASCII `!=`, `<=`, `>=` already cover them), and forced
the Gradle JVM to UTF-8 via `org.gradle.jvmargs = -Xmx3G -Dfile.encoding=UTF-8`; the stale
CP1251 daemon was stopped. Root cause and byte evidence in evidence-log 2026-11-11.
Status: `compiled only`, in-client `unverified`.

Next run: load Mellow v3.5, set time 4000, check the day sky is lit. `log-probe` for
`Starting custom uniform resolving`, `Failed to resolve uniform`, `Duplicate uniform`, and any
new `ExceptionInInitializerError`. `biome` / `biome_precipitation` / `BIOME_PALE_GARDEN` are still
expected to warn until `BiomeUniforms` is ported (known gap, does not affect the sky test).
Then E-LITE: `world_time` / `light_mix` advance.
Kill condition unchanged: Mellow still dark at 4000 with no custom-uniform messages =>
expression engine is not the cause; inspect the upload path.
## 2026-11-11 - shadow probe deployed, awaiting one run

Deployed `oculus-mc1.12.2-0.1.jar` (3 223 334 B, 23:13), previous `.bak-20261111-2313`.
Status: probe only, `unverified`.

Why: user reports "shadow projection not stuck to the player" in Sildur's / Mellow / Photon,
correct in Complementary / Solas. Static work first:
- `shadow/ShadowMatrices.java` is 1.16.5's algorithm verbatim and still carries 1.16.5's own
  expected-value self tests (`ShadowMatrices.Tests`), so the matrix maths is not re-derived here.
- transform chain checked and consistent: shadow FBO + viewport set in `Pass.use()`
  (`shadowViewport` -> `0,0,shadowMapResolution,shadowMapResolution`), depth cleared every frame in
  `prepareRenderTargets` (`DeferredWorldRenderingPipeline.java:940-942`), sodium chunks get
  `P * S` via `ShadowRenderingState.getShadowModelViewProjection()`, entities get P (fixed-function
  projection) and S (absolute model-view load in `setupGlState`), and Relictium makes chunk
  geometry camera-relative, which is the space the absolute shadow model-view expects.
- therefore the two unverified links are: (a) does the light-space view follow the camera at all,
  (b) are the matrices the shaders read the same ones the map is rasterised with.

Probe added (TEMPORARY, remove after this slice): `ShadowRenderer.shadowAnchorProbe`, tag
`[SHADOWX]`, one line per 5 s, single global timer `lastShadowAnchorLog`. Prints hpl, resolution,
interval, sunPathRotation, shadow angle, camera position, `uvCam` = camera origin projected through
P*S (0.5,0.5 means the map is centred on the player; drift while walking means world-anchored),
`uvFeet`, the model-view translation, and the GL-readback projection against the uniform
projection.

Next run: Sildur's Vibrant Extreme, stand still ~10 s, then walk ~30 blocks for ~10 s.
`log-probe` for `[SHADOWX]`. Interpretation:
- uvCam stays ~(0.5,0.5) while walking and glPj == pj => the map follows the player; the defect is
  in what the shaders read (shadowLightPosition / the inverse matrices) or in sampling state.
- uvCam drifts with X/Z => the shadow view is world-anchored; fix the camera translation.
- glMv3/glPj differ from mv3/pj => the map is rasterised with different matrices than the uniforms.
Photon's tiled "many copies" is a separate defect (render-target size/UV), not covered by this probe.
## 2026-11-11 - shadow model-view translation fixed, redeployed

Deployed `oculus-mc1.12.2-0.1.jar` (3 223 346 B, 23:41), previous `.bak-20261111-2341`.
Status: `compiled only` + offline self-test green, in-client `unverified`.

Root cause (measured, not inferred): `PoseStack.Pose.pose()` returns a copy, so `ShadowMatrices`
lost both `translate(0,0,-100)` and the grid-snap offset. Probe evidence and the exact numbers are
in evidence-log 2026-11-11 ("shadow anchor"). `PoseStack.setIdentity()` added; both translates now
go through `PoseStack.translate`. Also fixed `createPerspectiveMatrix` m33=1 -> 0.

Verification already done offline: `ShadowMatrices$Tests` passes all four cases, including
`model view at dawn` vs 1.16.5's expected `(0.38002151, 1.0264281, -100.44631)`.

Next run: Sildur's Vibrant Extreme (then Mellow v3.5, then Photon). `[SHADOWX]` must now print a
non-zero `mv3`, magnitude around 100 (e.g. `~(-0.4, 1.0, -100.4)`), and `uvCam` depth must differ
from `-1.953e-4`. Visual check: block shadows attached to blocks, no crawling while walking.
If `mv3` is still zero, the probe is reading a different matrix than the one loaded into GL and
that becomes the next question - do not re-open the PoseStack copy finding.
Photon's tiled "many copies" and the `framemod8` / `BiomeUniforms` items are still unstarted.
Probe cleanup list: `[SHADOWX]` (`ShadowRenderer.shadowAnchorProbe`) is TEMPORARY, remove once
shadows are confirmed in-client.
## 2026-11-12 - full shadow handoff plan written

`docs/plan-2026-11-11-shadow-handoff.md` (543 lines) is now the single self-contained brief for
shadow work: environment/build rules, verified state with probe numbers, pipeline map with
file:line, fixed defects, DEAD list, ten open defects (S-1..S-10) each with symptom / evidence /
hypotheses / instrument / acceptance, instrumentation rules and trap catalogue, test protocol,
invariants, and an ordered execution plan.

Status after the 23:41 deploy, verified 2026-11-11 in-client (65 `[SHADOWX]` samples, Sildur's
Vibrant Extreme): shadow model-view translation is correct (`mv3` non-zero, |z| ~ 100,
`glMv3 == mv3` in all 65), `[SHADOW] be=` non-zero, `err=0`. Remaining shadow complaints from the
user are quality-shaped and recorded as S-1 (random per-block darkening / acne) and S-2 (blocky
stair-stepped silhouettes); neither has an instrument yet, both have a stated kill condition.
`[SHADOWX]` is still TEMPORARY and is still in the jar.
## 2026-11-14 - terrain-shadow round trip and map ground truth instrumented

Deployed `oculus-mc1.12.2-0.1.jar` (3 253 978 B, 12:42, SHA-256
`9C23C8526AE7FCA329ECDD2D5BCDAC4297BCABC3D8FEA5918ABDE47058F4EFA5`), previous
`.bak-20261114-1242` (3 250 109 B). `clean` was not run; both edited classes have fresh
timestamps in `build/classes/java/main` (12:41:45-46), so the jar contains the probe.
Status of the probes: `compiled only`.

Why these two probes and not more matrix readbacks. Every existing shadow probe is
self-referential: `[SHADOWMVP]` compares a uniform against the product that produced it,
`[SHADOWDIR]` compares the shadow camera against the pack sun uniform derived from the same
`CelestialUniforms.getShadowAngle()`, `[SHADOWX]` compares the loaded GL matrix against the
matrix it was loaded from. None of them touches the map contents or the pack's own algebra.
The user's report is narrow and structural: terrain shadows are rotated ~90 degrees and
stretched, entity shadows are correct. Terrain and entities share P and V; the only thing
terrain does that entities do not is the pack's round trip

    position     = shadowModelViewInverse * shadowProjectionInverse * u_ModelViewProjectionMatrix * v
    gl_Position  = shadowProjection * shadowModelView * position

which collapses to `u_MVP * v` only if the four uniforms are true inverses of the pair that
formed `u_MVP`. A mismatch there rotates and stretches terrain inside the map while entity
shadows, drawn straight through the GL stack with the same P * V, stay correct.

**`[SHADOWMAT]`** (`IrisChunkProgram.setup`, shadow pass, shares the `[SHADOWMVP]` 5 s gate).
Reads `shadowProjection`, `shadowModelView`, `shadowProjectionInverse`,
`shadowModelViewInverse`, `u_ModelViewProjectionMatrix` back from the live chunk program and
prints, in double precision:
- `|V*Vi-I|`, `|P*Pi-I|` - are the inverse uniforms actually inverses;
- `|shader(P*V*Vi*Pi*MVP)-MVP|` - does the shader's composition equal the direct transform;
- `|V-Vengine|`, `|P-Pengine|` - is either uniform stale relative to
  `ShadowRenderer.MODELVIEW` / `PROJECTION`.

Kill: `|shader(...)-MVP| <= 1e-4` means the terrain round trip cancels; terrain geometry is not
the defect and the search moves to the pack-side sampling path.

**`[SHADOWGRID]`** (`ShadowRenderer.shadowGridProbe`). 5x5 points at -80/-40/0/40/80 blocks
around the player. For each: raycast the ground from y=255 down, raycast from just above it
toward the shadow light for occlusion ground truth, convert to the **feet-relative** anchor the
chunk draw actually uses (not the eye), project through the engine's own P and V, read the map
at the plain uv and after BSL's `shadowMapBias` warp, and print three 5x5 grids:

    raw  |...|   map at the projected uv      warp |...|   map at the warped uv
    want |...|   S = a caster blocks the sun, L = surface is lit

with `G` map depth == surface depth, `F` something in front, `B` something behind, `.` clear,
`?` block not loaded. Summary counts: `rawCorrect`, `leak` (shadowed but map shows the bare
surface), `phantom` (lit but something in front), `nothing`, `behind`, `unloaded`.
Grid rows print only for the first 4 samples; the summary prints every 5 s.

Kill criteria:
- `raw` agrees with `want` -> the map is correct under the engine's projection; defect is in
  sampling or in the residual round trip, not in terrain rasterisation.
- `raw` mostly `.` or `G` where `want` is `S` -> terrain in the map is displaced from where the
  shader samples it; the class of disagreement names the cause.
- `raw` good but `warp` bad (or reverse) -> rasterisation warp and sampling warp disagree; that
  stretches shadows, it does not rotate them.

Next run, BSL v10.1.8, in this order:
1. Stand still on open flat ground (not flying - the previous session's samples were taken at
   y=133 in the air, where the map has nothing under the eye), `/time set 6000`, wait ~15 s.
2. Walk ~30 blocks in one direction for ~10 s without rotating the camera.
3. Rotate the camera 90 degrees slowly, ~5 s.
4. `/time set 12000`, repeat step 2.
Then `log-probe` for `[SHADOWMAT]` and `[SHADOWGRID]`. Report `feet=`, `sun=`, the three grids
of one sample, and the `[SHADOWMAT]` diffs verbatim. `[SHADOWBOX]` still prints 3 grids and is
now redundant but harmless.

Probe cleanup list grows by `[SHADOWMAT]` (`IrisChunkProgram`, helpers `iris$toDoubleArray`,
`iris$readUniformMatrix`, `iris$multiply`, `iris$identity`, `iris$maxAbsDiff`, `iris$engineMatrix`)
and `[SHADOWGRID]` (`ShadowRenderer.shadowGridProbe`, `classifyShadowSample`).
