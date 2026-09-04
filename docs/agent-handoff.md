# Agent handoff

Один файл, перезаписывается. История живёт в git и в evidence-log.

## Текущая задача

TERRAIN RENDERING — корень найден через анализ форка **/Oculus** (`Oculus/oculus-1.12.2`,
пакет `net.oculus`, 1.12.2 + Relictium). В НАШЕМ порту `iris_ModelOffset` — это
**VERTEX ATTRIBUTE**, питаемый Relictium's `MODEL_OFFSET` = `camera.getChunkModelOffset`
= `chunkBlockPos - cameraX` (**CAMERA-RELATIVE**, подтверждено в
`Relictium/.../ChunkCameraContext.java:17-20`). Рабочий форк ставит
`iris_ModelViewMatrix` = live GL modelview (per-chunk) и `iris_ModelOffset` = 0 (его
линкер биндит uniform к attribute-поинту `MODEL_OFFSET`, поэтому uniform остаётся 0).
Наш правильный фикс: `iris_ModelViewMatrix = gbufferModelView * T(cameraPos)`, где
`gbufferModelView` = **CAMERA** modelview. БАГ: `gbufferModelView` захватывался как
per-chunk/sky матрица в `MixinLevelRenderer.iris$renderTerrainShadows` (setupTerrain
INVOKE перезахватывал modelview). ФИКС (задеплоен 2026-08-27 21:42): не перезахватывать
modelview в setupTerrain — оставить camera modelview из `iris$beginLevelRender`.
Добавлена проба `[IRISMV]` (gbufT vs liveT) для подтверждения захвата.

## Статус

- **Кластер A (текстура/атлас/альфа, баги 1,4,5): `compiled only` → ЗАДЕПЛОЕН 2026-08-28 19:42, НЕ проверен в клиенте.** Правка `ProgramSamplers.update()` форсирует `OpenGlHelper.setActiveTexture(defaultTexUnit)` (юнит 0) после бинда самплеров вместо восстановления сохранённого юнита. Корень подтверждён mc-source: ваниль `RenderItem`/`RenderEntityItem`/`ParticleManager`/`Render.renderShadow` НЕ вызывают `setActiveTexture` — полагаются, что активный юнит = 0; утечка активного юнита (≠0) из-за DSA-недоступности вела к тому, что ванильный `bindTexture` ложился на юнит 1, а gbuffer-сэмплер `texture` (юнит 0) брал не ту текстуру → solid/белые квадраты и тень-атлас. Добавлена проба `[ATUNIT]` (не-нулевой активный юнит, max 5).
- **Кластер C (reload → entity glow / player vanish, баг 8): `compiled only` → ЗАДЕПЛОЕН 2026-08-28 20:44, НЕ проверен в клиенте.** Корень (mc-source): entity-рендер полагается на дефолтное GL-состояние и не переустанавливает его; предыдущий pass (shadow/composite/terrain) может оставить утёкший additive blend (мобы светятся) / не-нулевой active unit (атлас на неверном юните). entity-путь НЕ вызывает Pass.use() (matchPass только для terrain/sky), поэтому наследует blend от terrain-pass; terrain свой override имеет, entity — нет → restore() возвращает утёкший blend. ФИКС: `GbufferPrograms.beginEntities()`/`beginBlockEntities()` форсируют `disableBlend()` + `setActiveTexture(0)` + `enableDepth()` + `enableCull()` + `depthFunc(515)` + `alphaFunc(516,0.1F)` ДО отрисовки entity (не перезаписывается Pass.use, т.к. тот не вызывается). FBO НЕ ребиндим (entities в gbuffer, не в default). Добавлена проба `[ENT]` (activeUnit/viewport/blend/fbo при аномалии, max 20).
- Terrain (Кластер E) всё ещё сломан (capture-гипотеза МЕРТВА). B/D не тронуты.
- **Shadow pass Phase A (entity + block-entity тени): `compiled only` → ЗАДЕПЛОЕН 2026-09-01 20:03 (bak-20260901-2003), НЕ проверен в клиенте.** Архитектурный фикс «2 windows» / tilted mobs: (a) `matchPass()` gated on `isRenderingShadow` — prevents gbuffer FBO rebind during shadow pass; (b) `ShadowRenderingState` expanded with `beginEntityFiltering`/`shouldRenderEntity`/`shouldRenderBlockEntities`; (c) `MixinRenderManager` added — HEAD-inject cancellable on `renderEntityStatic`/`renderMultipass` gates entity rendering per shadow pack directives; (d) `MixinTileEntityRendererDispatcher` added — HEAD-inject on `render(TE, float, int)` gates block entity rendering; (e) `ShadowRenderer.renderShadows` calls `beginEntityFiltering` before `rg.renderEntities()`.  НЕ биндит shadow-gbuffer-программу — entities may render without depth program. См. evidence-log 2026-09-01. Terrain-тени (Phase B) НЕ сделаны.
- **Shadow entity program binding (#7 fix): `compiled only` → ЗАДЕПЛОЕН 2026-09-02 19:07 (bak-20260902-1907), НЕ проверен в клиенте.** Фикс корня "mob shadow = atlas": ShadowRenderer теперь биндит shadow program (`shadow.vsh/fsh`) через `beginPass(table.match(SHADOW, ...))` перед `rg.renderEntities()`.  Lambda-коллбэк от DeferredWorldRenderingPipeline → beginPass(shadowPass) → binds FBO (already bound, no-op) + program.  After entity rendering, `Program.unbind()`.  Fork comparison: modern Iris uses layer system (shadow RenderType) → same result.  See evidence-log 2026-09-02.
- **КОРЕНЬ «2 windows» НАЙДЕН СТАТИЧЕСКИ (2026-08-29, 4-й срез, через сравнение с форком `net.oculus`):** наш `ShadowRenderer.renderShadows` (399-534) рисует entity через ванильный `rg.renderEntities(...)`, но main-pass миксины НЕ shadow-гейчены ⇒ ребиндят main FBO во время shadow-прохода → «2 окна». ФИКС (2026-09-01): (a) `matchPass()` gated on `isRenderingShadow`; (b) `ShadowRenderingState.beginEntityFiltering` + `shouldRenderEntity` + `shouldRenderBlockEntities`; (c) `MixinRenderManager` HEAD-inject on `renderEntityStatic`/`renderMultipass`; (d) `MixinTileEntityRendererDispatcher` HEAD-inject on `render(TE,float,int)`; (e) `ShadowRenderer.renderShadows` calls `beginEntityFiltering` before `rg.renderEntities()`. Детальное сравнение 4 систем: **`docs/render-pipeline-analysis.md`** (создан 2026-08-29).
- **Краш при загрузке (2026-08-28/29) — НЕ код порта:** native crash в OpenAL64.dll (`alcCreateContext`), звук, не GL. Деплой Кластера A+C оправдан.
- Last deployed: oculus-mc1.12.2-0.1.jar (reobf, 2026-09-04 23:56, bak-20260904-2356,
  commit 126686f54) + relictium-1.2.0.jar. ULTRA-session verdicts (evidence-log
  2026-09-05): shadow prog bound OK (126==126), SKYTEX leak DEAD, composite steady
  error is 1281@pass0 (1282 reload-linked), terrain fork resolved → terrain draws
  execute but rasterize ~nothing (depth empty, after-terrain ~black, composite paints
  sky); branch "composite destroys good data" DEAD. Next: modelOffset-attribute vs
  patched terrain shader + fork; [SKYMOON] tag split; ULTRA blowout timing question.
  НЕ проверено в клиенте (след. срез).

## Что развёрнуто

- Deploy (active): oculus-mc1.12.2-0.1.jar = source-билд с Кластер-A фиксом (active-unit
  forced 0 в ProgramSamplers.update + проба [ATUNIT]) И Кластер-C фиксом (reset GL-состояния
  в GbufferPrograms.beginEntities/beginBlockEntities + проба [ENT]) И Shadow-pass Phase A
  (настоящий renderShadows: entity+block-entity тени, ВЫЗОВ теперь зажёгся в
  MixinLevelRenderer.iris$renderTerrainShadows + пробы [SHADOW]) И Shadow architecture fix
  (matchPass gated on isRenderingShadow + MixinRenderManager + MixinTileEntityRendererDispatcher
  + beginEntityFiltering); reobf 2026-09-01 20:03.
   НЕ содержит LevelRenderer (это source-сборка, не реверт-джар). Terrain-тени НЕ сделаны.
- Backup предыдущего active: oculus-mc1.12.2-0.1.jar.bak-20260829-2211 (был bak-20260829-2200, bak-20260829-2049, bak-20260829-2033, bak-20260829-1908, bak-20260828-2044).
- Backup предыдущего active (this build): oculus-mc1.12.2-0.1.jar.bak-20260901-2003.
- Revert-источник сохранён: oculus-mc1.12.2-0.1.jar.bak-20260823-0004 (последний с LevelRenderer).
- Backup сломанного: oculus-mc1.12.2-0.1.jar.bak-20260827-2102.
- Deploy: oculus-mc1.12.2-0.1.jar (reobf) + relictium-1.2.0.jar.
- Пак: ComplementaryUnbound r5.2.2.

## БЛОКЕР переименования (rename out of net.minecraft) — вторично

Раз terrain теперь чиним в source (без старого LevelRenderer), переименование менее
критично, но пользователь его хотел. Старый `LevelRenderer.java` (полная реализация)
НЕ в git (там только заглушка из ac6432205), декомпилятора нет. Варианты: (a) юзер
даёт старый `LevelRenderer.java`; (b) реконструировать из bytecode; (c) оставить
откачанный jar. Сейчас НЕ блокирует terrain.

## Что нашли

- `iris_ModelOffset` в нашем порту — VERTEX ATTRIBUTE, биндится к Relictium's
  `MODEL_OFFSET` (`SodiumTerrainTransformer.java:56,144`); Relictium питает его
  camera-relative оффсетом `chunkBlockPos - cameraX` (`ChunkCameraContext.java:17-20`,
  `MultidrawChunkRenderBackend.java:488-490`). Это НЕ uniform, поэтому значение
  действительно camera-relative (в отличие от рабочего форка, где uniform остаётся 0).
- Корректный `iris_ModelViewMatrix` при camera-relative `iris_ModelOffset`:
  `gbufferModelView * T(cameraPos)` (cameraPos = -translationColumn(gbufferModelView)).
  Доказано: `V·(pos+M) = gbufferModelView·worldPos` при M = chunkOrigin - cameraPos.
- БАГ был в ЗАХВАТЕ: `gbufferModelView` перезахватывался в `iris$renderTerrainShadows`
  (setupTerrain INVOKE) из GL-стека, где на тот момент матрица = sky/per-chunk, а не
  camera. Поэтому `gbufferModelView` был per-chunk, и `V = gbufferModelView*T(cameraPos)`
  давал двойной translation → коллапс. ФИКС: перезахватывать в setupTerrain только
  projection, modelview оставлять из `iris$beginLevelRender` (camera modelview).
- FPS 60 vs 180: каждый-кадр glReadPixels в MixinRenderGlobal.iris$endTerrainLayer
  (удалён ранее). Периодические зонды (every 30 frames) дают стуттер, не постоянный 60.

## План

1. **[FIX — DEAD]** iris_ModelViewMatrix = gbufferModelView * T(cameraPos) + capture-fix
   в MixinLevelRenderer — НЕ исправил terrain (проба [IRISMV] gbufT==liveT, пользователь
   подтвердил terrain всё ещё сломан). Гипотеза мертва.
2. **[BLOCKED — нужен полный список багов]** Пользователь нашёл МНОГО багов, terrain —
   лишь один. Ждём перечень от пользователя, чтобы увидеть объём и паттерн (все ли
   матрично/координатные? все в одном pass? visual vs crash?).
3. **[CLEANUP — отложено]** Снять TEMPORARY зонды ([IRISMV] новый; [READBACK]/[DEPTHCOV]/
   [GLERR]/[IrisGbufPix]/[IrisMainPix]/[TERRAIN FB] старые) после выяснения объёма багов.
4. **[SEPARATE BUG]** Mob shadow = entity atlas (texture-unit conflict) — исследовать
   отдельно (возможно часть общего списка).

## Живые гипотезы

- **Shadow bug (mob shadow = entity atlas):** отдельный texture-unit conflict (исследовать отдельно).
- (old) shadow pass no-op → black terrain: исправлен clearDepthToLit (2026-08-24).
- **TERRAIN — гипотеза МЕРТВА (см. Убитые).** Пользователь подтвердил: terrain всё ещё
  сломан, ИХ много. Ждём полный список багов от пользователя для переоценки объёма.

## Убитые гипотезы

- "iris_ModelViewMatrix = gbufferModelView достаточно" — INSUFFICIENT (2026-08-27).
- "FPS 60 vs 180 от архитектуры рендера terrain" — RULED OUT (2026-08-27, readPixels
  в MixinRenderGlobal удалён; периодические зонды дают стуттер, не 60).
- A/B/C1/C3/attribute-binding — RULED OUT / DEAD (см. evidence-log 2026-08-23/24).
- "gbufferModelView захватывался как per-chunk/sky (перезахват в setupTerrain) →
  двойной translation" — DEAD (2026-08-27): проба [IRISMV] gbufT == liveT во всех 5
  samples ⇒ gbufferModelView УЖЕ равен live GL modelview на chunk-draw. Захват не был
  корнем (либо capture-fix не изменил эффективную матрицу). Фикс (не перезахватывать
  modelview в setupTerrain + V=gbufferModelView*T(cameraPos)) terrain НЕ исправил.
  Корень — другой; ждём полный список багов от пользователя.

## Процесс сборки

- `clean compileJava reobfJar --no-daemon`. Деплой: только oculus-mc1.12.2-0.1.jar
  + relictium-1.2.0.jar. Бэкап `<имя>.bak-yyyyMMdd-HHmm`.
- **ВАЖНО (2026-08-28): upstream reference tree `C:\Users\arwar\AppData\Local\Temp\opencode\iris-upstream\`
  УДАЛЁН.** `iris-ref` больше не может сравнивать с upstream 1.16.5 — использовать
  только порт-source + `mc-source` (ваниль/Forge). Для сравнения с современным Iris
  есть `I:\MINECRAFT_MODS\Iris` (новее baseline), но он отличается от нашего порта.
- Для быстрой проверки компиляции достаточно `compileJava` (без `clean`); `clean`
  — только для финальной сборки перед деплоем.

## Незакрытая уборка (TEMPORARY зонды)

Oculus DeferredWorldRenderingPipeline: [READBACK] (debugReadback/debugDepthReadback/
debugDepthCoverage, 992-1100), [GLERR] (debugGlError 1105), [IrisGbufPix] (1261),
[IrisMainPix] (1312), [TERRAIN FB] (1435), [IrisBegin]/[IrisPass]/[IrisEnd]/
[IrisEnd2]/[IrisEndPass] (Probe.log). Relictium: [ATLAS BIND] (убран из
MixinMultidrawChunkRenderBackend; остаток в Relictium-логах).

## Bug inventory (2026-08-27, от пользователя)

Пользователь перечислил 7 багов на текущем деплое (source-билд с capture-fix,
terrain сломан). Категоризация:

- **Кластер A — текстура/атлас/альфа (1, 4, 5):**
  - 1: вблизи эффекты теряют альфа → solid-квадраты.
  - 5: выброшенные предметы теряют альфа → белый квадрат (атлас не забинден).
  - 4: тень моба становится его атласом с неверным UV-repeat (16 при малом
    атласе, 9 при большом) — texture-unit conflict / state leak.
  - Общий корень (гипотеза): пайплайн не биндит нужную текстуру на нужный
    юнит для entity/item/particle/shadow и/или не сбрасывает GL-состояние →
    старая текстура (атлас моба) сэмплится. Подтверждается port-docs
    (открытый баг "mob shadow = atlas"; sky оставляет атлас забинденным) и
    AGENTS.md (DSA/state-divergence). Upstream Iris биндит shadow-depth на
    выделенный юнит 4 с compare-mode и использует in-shader alpha-discard +
    pack blend-директивы.
- **Кластер B — небо/облака (3):**
  - 3.1 небо только сверху, низ чёрный; 3.2 растянутая текстура высоко;
    3.3 облака смешаны с ванильными (шейдерный шум × ванильный шум).
  - Вероятно: проекция неба (vanilla renderSky = gluPerspective(far*2)) не
    реплицируется под шейдер-пайплайном + атлас оставлен забинденным (P1b).
- **Кластер C — reload/состояние (6):** перезагрузка шейдеров не сбрасывает
  всё состояние → непредсказуемо. Пайплайн не делает полный state-reset.
- **Кластер D — entity/игрок (7):** в 3-м лице игрок не всегда виден
  (только тело, без ног/рук). Интерференция entity/shadow pass.
- **Кластер E — terrain (2):** terrain "прозрачна" (было "коллапс"). Capture-
  гипотеза МЕРТВА (см. Убитые). Реальный корень неизвестен.

Приоритет не подтверждён пользователем. Предложение: начать с Кластера A
(наибольший визуальный impact, вероятно один корень).

## Порядок исправления (execution plan) — 2026-08-27

Terrain (Кластер E) — строго ПОСЛЕДНИЙ. Идём по шагам: один кластер за раз.
Для каждого: исследование → дизайн → правка → сборка+деплой → проверка в клиенте
(log-probe + визуально) ДО перехода к следующему.

0. **Фундамент (cross-cutting, реализуется в шаге 1):** единый state-management
   слой `PipelineState` / `bindIrisSamplers()` + save/restore (blend, alpha,
   activeTexture, depthMask), компенсирующий отсутствие DSA (bind-then-operate
   оставляет FBO/текстуру забинденной — AGENTS.md). Используется во всех шагах
   1/2/3/4. Без него точечные правки — whack-a-mole.

1. **Кластер A — текстура/атлас/альфа (баги 1, 4, 5)** [high]
   - Найти: где пайплайн биндит юниты для entity/item/particle; почему альфа
     теряется; какая «тень» видна (shadow pass no-op → ванильный blob или
     композит); где state-leak (кто не восстанавливает activeTexture/blend).
   - Дизайн: `bindIrisSamplers()` (atlas=0, lightmap=1, shadow-depth на
     выделенном юните с compare-mode) + save/restore вокруг каждого pass.
   - Правка: миксины-обёртки (не трогать ванильные рендереры).
   - Проверка: эффекты/предметы имеют альфа (не solid/белые квадраты); тень моба
     нормальная, не его атлас.

2. **Кластер C — reload/состояние (баг 6)** [medium]
    - Найти: reload-путь (F3+R), что не сбрасывается.
    - Дизайн: `resetPipelineState()` (тот же слой из шага 1) на reload + между
      pass; re-init самплеров/текстур/программ.
    - Правка + проверка: перезагрузка шейдеров не порождает новых багов,
      состояние предсказуемо.
    - **Исследовано 2026-08-28 (port-docs + iris-ref + чтение Iris.java):** порт УЖЕ
      делает полный teardown+recreate на reload: `Iris.reload()` (Iris.java:503) →
      `destroyEverything()` → `PipelineManager.destroyPipeline()` (в т.ч.
      `resetTextureState()` биндит 0 на юниты 0–7 и возвращает активный юнит в
      TEXTURE0) → `loadShaderpack()` + `preparePipeline()` (пересоздаёт всё с нуля,
      `SystemTimeUniforms.COUNTER`/`TIMER` сброшены). `DeferredWorldRenderingPipeline`
      НЕТ метода `reload()` (только `destroy()` :777). ⇒ "не сбрасывает состояние" —
      НЕ отсутствие state-reset. Вероятные причины: (а) reload-клавиша — plain
      `KEY_R` (Iris.java:685), НЕ F3+R → перезагрузка шейдеров при нажатии R в чате/
      геймплее = "непредсказуемо"; (б) исключение в `loadShaderpack()`/`preparePipeline()`
      (ловится в handleKeybinds:146, НО не в toggleShaders/TextureFormatLoader.reload/
      IrisApiV0ConfigImpl) → пайплайн уничтожен, но не пересоздан = сломанный рендер.
      Нужна проверка в клиенте: ловится ли ошибка в логе при reload, и триггерится ли
      reload нажатием R (без F3).

3. **Кластер B — небо/облака (баг 3)** [medium]
   - Найти: sky-pass проекция (нужна perspective(far*2) как ваниль
     EntityRenderer.renderWorldPass); atlas-leak (lead P1b); смешивание с
     ванильными облаками.
   - Дизайн: sky/clouds как отдельный pass с собственным setup матриц +
     изолированный save/restore; заглушить ванильный renderClouds.
   - **Реимплементация 3 disabled-миксинов** (см. «Анализ disabled mixins»):
     TweakFarPlane → EntityRenderer.setupCameraTransform; ModelViewBobbing →
     EntityRenderer.applyBobbing/hurtCameraEffect; SunMoonToggle →
     RenderGlobal.renderSky + Tessellator.draw. Зарегистрировать в
     mixins.oculus.json (`MixinTweakFarPlane`, `MixinModelViewBobbing`,
     `sky.MixinLevelRenderer_SunMoonToggle`).
   - Проверка: небо по всему горизонту (не только сверху), без растянутой
     текстуры; облака — шейдерные, не смешаны с ванильными.

4. **Кластер D — entity/игрок (баг 7)** [medium]
   - Найти: рендерится ли локальный игрок целиком в entity-pass; не вырезает ли
     shadow/culling части модели; связь с шагом 1.
   - Дизайн: покрывается state-слоем (шаг 1) + проверка, что entity-pass не
     пропускает части модели; blend/alpha модели (enableAlpha + TRANSPARENT_MODEL).
   - Проверка: в 3-м лице игрок виден целиком (тело+ноги+руки).

5. **Кластер E — terrain (баг 2)** [high, САМЫЙ ПОСЛЕДНИЙ]
   - Переисследовать (capture-гипотеза МЕРТВА, gbufT==liveT): «прозрачна» —
     blend/alpha или depth? gbuffer-setup attachment'и; не затирает ли
     composite/небо; сравнение со старым jar bak-20260823-0004 (где terrain
     работал) — что изменилось в source (git diff недоступен для jar; декомпилятора
     нет → байткод-реконструкция или бинарное сравнение классов).
   - Дизайн/правка: TBD после переисследования.
   - Проверка: terrain не прозрачен, рендерится на месте.

Правило сборки/деплоя: `clean compileJava reobfJar --no-daemon`; деплой только
oculus-mc1.12.2-0.1.jar; бэкап `<имя>.bak-yyyyMMdd-HHmm`; затем log-probe +
визуальная проверка. Не деплоить без проверки.

## План работ (design) — 2026-08-27

НЕ исправлять сходу. План по каждому кластеру: что найти / как исправить /
где / как спроектировать. Порядок: A → C → B → D → E.

### A. Текстура/атлас/альфа (баги 1, 4, 5)
- Симптомы: эффекты/предметы теряют альфа → solid/белый квадрат; тень моба =
  его атлас с UV-repeat 16 (малый атлас) / 9 (большой).
- Что найти:
  - Где пайплайн биндит юниты для entity/item/particle (activeTexture/bindTexture).
    Искать миксины RenderManager / RenderEntityItem / ParticleManager или setup
    в DeferredWorldRenderingPipeline.
  - Почему альфа теряется: ставится ли GL blend/alpha-test, или шейдер должен
    делать in-shader discard (как upstream), а порт этого не делает.
  - Какая «тень» видна: shadow pass — no-op (clearDepthToLit), значит это
    ванильный blob-shadow (Render.renderShadow) или композит. Какая текстура на
    юните, который сэмплит shadow/lightmap при отрисовке тени.
  - Где state-leak: кто не восстанавливает activeTexture/blend после entity-рендера.
- Где (из исследования):
  - port-docs: открытый баг «mob shadow = atlas» (texture-unit conflict); sky
    оставляет атлас забинденным (lead P1b); atlas=0, lightmap=1.
  - Upstream (modern Iris): IrisSamplers (ALBEDO=0, LIGHTMAP=2, shadow-depth на
    unit 4 с compare-mode), ShadowRenderer.configureSamplingSettings,
    in-shader AlphaTest (discard), BlendModeOverride (blend из pack-директивы).
  - Vanilla: RenderEntityItem.doRender (alphaFunc 516/0.1, enableBlend,
    tryBlendFuncSeparate), ParticleManager.renderParticles (enableBlend,
    alphaFunc 516/0.0039, depthMask), Render.renderShadow (enableBlend, depthMask false).
- Как исправить (предложение):
  - Слой управления юнитами, аналог IrisSamplers: перед каждым pass
    activeTexture(GL_TEXTURE0+i) + bindTexture(id) для atlas(0)/lightmap(1)/
    shadow-depth (выделенный юнит, compare-mode).
  - Альфа: либо GL blend+alpha-test вокруг entity/particle/item, либо in-shader
    discard (как upstream) — зависит от генерируемых программ порта.
  - Тень моба: либо реализовать настоящий shadow pass (большая задача), либо
    гарантировать, что ванильный blob-shadow биндит свою текстуру (сброс
    activeTexture на 0 + bind нужной) перед Render.renderShadow.
- Как спроектировать: единая bindIrisSamplers() в начале каждого pass +
  централизованный save/restore (blend, alpha, activeTexture, depthMask),
  компенсируя отсутствие DSA (bind-then-operate оставляет FBO/текстуру
  забинденной — AGENTS.md). Не менять ванильные рендереры, только миксины-обёртки.

### B. Небо/облака (баг 3)
- Симптомы: небо только сверху, низ чёрный; растянутая текстура высоко; облака
  смешаны с ванильными (шейдерный шум × ванильный шум).
- Что найти:
  - Как порт рисует небо (миксин renderSky/renderClouds или sky-pass пайплайна).
  - Реплицирует ли проекцию: ваниль renderSky НЕ ставит проекцию, полагается на
    EntityRenderer.renderWorldPass → gluPerspective(farPlaneDistance*2) (и *SQRT_2).
    Порт должен выставить ту же проекцию для sky-pass.
  - Оставляет ли атлас забинденным (lead P1b) → небо/облака сэмплят атлас.
  - Отключает ли ванильный renderClouds (иначе шейдер рисует поверх + ванильные
    просвечивают → «смешивание с шумами»).
- Где: MixinLevelRenderer (renderSky/renderClouds), DeferredWorldRenderingPipeline
  sky-pass, sky-шейдеры. Vanilla: RenderGlobal.renderSky:1302 (push/pop, нет
  проекции), renderClouds:1526 (bindTexture CLOUDS_TEXTURES, enableBlend).
- Как исправить: в sky-pass явно проекция = perspective(far*2), modelview =
  camera rotation (без translation); сброс activeTexture + bind sky/cloud текстур;
  отключить ванильный renderClouds (миксин-заглушка), если шейдер рисует облака.
- Как спроектировать: sky/clouds как отдельный pass с собственным setup матриц
  (как upstream Iris sky rendering), изолированный save/restore.

### C. Reload/состояние (баг 6)
- Симптомы: перезагрузка шейдеров не перезагружает всё, непредсказуемо, новые баги.
- Что найти: reload-путь (класс/миксин, F3+R), сбрасывает ли GL-состояние и
  ре-инит самплеров/текстур/программ; какие глобальные состояния не сбрасываются.
- Где: Iris reload hook (IrisApi / reload / ResourceManager), миксины. port-docs:
  ничего про reload не задокументировано.
- Как исправить: полный state-reset в reload (re-init самплеров/текстур, сброс
  activeTexture/blend/alpha/depthMask, переинициализация shadow-FBO и пайплайна);
  reload пересоздаёт программы/samplers заново, не переиспользует старые привязки.
- Как спроектировать: resetPipelineState() — та же функция, что в A для
  save/restore, вызывается и на reload, и между pass.

### D. Entity/игрок (баг 7)
- Симптомы: 3-е лицо — игрок не всегда виден (только тело, без ног/рук).
- Что найти: рендерится ли локальный игрок целиком в entity-pass; не вырезает ли
  shadow pass/culling части модели (ноги/руки); связано ли с A (текстура/бленд частей).
- Где: RenderPlayer, EntityRenderer.renderPlayer, миксины entity-рендера,
  shadow-culling. Vanilla: RenderLivingBase.renderModel (enableAlpha,
  TRANSPARENT_MODEL blend profile для translucent слоёв).
- Как исправить: убедиться, что игрок рендерится целиком в entity-pass; shadow
  pass не влияет на видимость (пишет в shadow-FBO, не в экран); blend/alpha для
  модели выставлены (enableAlpha + TRANSPARENT_MODEL).
- Как спроектировать: покрывается state-слоем A + проверка, что entity-pass не
  пропускает части модели.

### E. Terrain (баг 2)
- Симптомы: terrain «прозрачна» (было «коллапс»). Capture-гипотеза МЕРТВА (gbufT==liveT).
- Что найти (переисследование): «прозрачна» — blend/alpha или depth? пишет ли
  terrain depth/цвет в gbuffer; не затирает ли composite/небо; gbuffer-setup
  attachment'и; сравнение со старым jar (bak-20260823-0004), где terrain работал —
  что изменилось в source (git diff недоступен для старого jar; декомпилятора нет).
- Где: IrisChunkProgram, terrain-pass, gbuffer setup (FramebufferPack/RenderTargets),
  composite. Сравнение с старым jar ограничено.
- Как исправить: TBD после переисследования. Возможно регрессия текущего source
  (в старом jar terrain работал).
- Как спроектировать: TBD.

### Кросс-катинг (общий дизайн)
- Единый state-management слой (PipelineState / bindIrisSamplers + save/restore)
  решает A, C, D (и частично B). Фундамент — без него правки будут whack-a-mole.
- Матричный setup для sky/clouds (B) — отдельный pass.
- Terrain (E) — отдельно, после A.

### Что НЕ делать
- Не править ванильные рендереры напрямую (только миксины-обёртки).
- Не воскрешать DEAD capture-гипотезу.
- Не деплоить до проверки в клиенте.

## Анализ disabled mixins (2026-08-27)

Пользователь предложил проверить, отключены ли миксины в disabled_phase1/
disabled_phase2 из-за неподдержки API 1.12.2 (→ реимплементация поможет) или
архитектурно не нужны. Результат: СМЕСЬ. Подтверждено mc-source: в 1.12.2 нет
GameRenderer/LevelRenderer (это EntityRenderer/RenderGlobal), нет PoseStack/
Matrix4f (Blaze3D), нет getProjectionMatrix / renderLevel(PoseStack) / bobHurt
(PoseStack) / resetProjectionMatrix / Tessellator.end — вместо них GlStateManager-
стек, Tessellator.draw(), EntityRenderer.setupCameraTransform/applyBobbing,
RenderGlobal.renderSky(float,int), RenderGlobal.loadRenderers.

### Реимплементируемые (отключены из-за API, функционально нужны)
- **MixinTweakFarPlane** (GameRenderer.getProjectionMatrix/renderLevel): тюнит
  far-plane под OptiFine (шейдерпаки зависят — вода/отражения). Реимплементация:
  хук в EntityRenderer.setupCameraTransform (GlStateManager.matrixMode +
  Project.gluPerspective) → тюн far-plane. Помогает Кластеру B (небо/проекция) + fidelity.
- **MixinModelViewBobbing** (GameRenderer.renderLevel/bobHurt/resetProjectionMatrix):
  бобинг/тошнота на modelview, а не projection (поведение OptiFine, нужно
  шейдерпакам). Реимплементация: хук в EntityRenderer.applyBobbing/
  hurtCameraEffect → применять к modelview (GlStateManager), не к projection.
  Камера/матрицы.
- **MixinLevelRenderer_SunMoonToggle** (LevelRenderer.renderSky(PoseStack),
  Tessellator.end): отключает солнце/луну по пайплайну. Реимплементация: хук в
  RenderGlobal.renderSky(float,int), очищать вершины солнца/луны; Tessellator.draw().
  Прямо по Кластеру B (небо: солнце/луна; «небо только сверху» может быть связано).

### Архитектурно мёртвые (не нужны, выкинуть)
- **MixinGameRenderer_NightVisionCompat** — пустой @Mixin без методов (заглушка).
- **MixinDisableFabulousGraphics** — тело NO-OP: «1.12.2 has no FABULOUS graphics
  mode». Fabulous в 1.12.2 не существует → не нужен.
- **GameRenderer.java** (phase1) — пустой stub `public class GameRenderer {}`.
- **LevelRenderer.java** (phase2) — пустой stub, все методы no-op. ВАЖНО: это НЕ
  рабочая реимплементация LevelRenderer, которую хотел вернуть пользователь ранее;
  та только в бинаре jar bak-20260823-0004 (декомпилятора нет).

### Вывод
3 реальных миксина отключены из-за несовпадения API 1.16+/1.12.2, не по
архитектурным причинам. Их реимплементация под 1.12.2 (через EntityRenderer/
RenderGlobal/GlStateManager/Tessellator.draw) полезна и закроет часть Кластера B
(небо/проекция) + fidelity камеры. НО они НЕ решают доминирующий Кластер A
(текстура/атлас/альфа), ни C/D/E. То есть — полезное дополнение, не серебряная
пуля. Мёртвые 2 миксина + 2 stub — выкинуть из рассмотрения.

### Место и процедура реимплементации (из git/staged, НЕ из папки disabled)

«Место» миксина определяется его именем и исходным путём в src (показан
git-status как rename `R` из `src/main/java` в `disabled_phase*`), а не
структурой папки disabled. Оригинальные пути:
- `src/main/java/net/coderbot/iris/mixin/MixinTweakFarPlane.java`
- `src/main/java/net/coderbot/iris/mixin/MixinModelViewBobbing.java`
- `src/main/java/net/coderbot/iris/mixin/sky/MixinLevelRenderer_SunMoonToggle.java`

Регистрация: `src/main/resources/mixins.oculus.json` — `"package":
"net.coderbot.iris.mixin"`, миксины перечислены по простому имени в `client[]`;
subpackage `sky` → префикс `sky.` (пример в JSON: `sky.MixinClientLevelData_
DisableVoidPlane`, `sky.MixinOptions_CloudsOverride`). Сейчас ни один из 3
полезных миксинов в JSON НЕ значится (удалены при disable) → при
реимплементации добавить: `MixinTweakFarPlane`, `MixinModelViewBobbing`,
`sky.MixinLevelRenderer_SunMoonToggle`. (`MixinDisableFabulousGraphics` из
`net.coderbot.iris.mixin.fabulous` шёл бы в fantastic-JSON, но он мёртвый —
не добавлять.)

Цели в 1.12.2 (подтверждено mc-source):
- **TweakFarPlane** → `EntityRenderer.setupCameraTransform` (проекция через
  GlStateManager.matrixMode + Project.gluPerspective). В 1.12.2 нет
  `getProjectionMatrix` → тюн far-plane там.
- **ModelViewBobbing** → `EntityRenderer.applyBobbing(float)` /
  `hurtCameraEffect(float)` (private — нужен accessor или redirect). Применять
  к modelview (GlStateManager), не к projection.
- **SunMoonToggle** → `RenderGlobal.renderSky(float, int)`; очищать вершины
  солнца/луны; `Tessellator.draw()` (не `end(BufferBuilder)`).

Процедура (выполнять на этапе Кластера B):
1. Создать реимплементированный миксин в src по оригинальному пакету
   (с 1.12.2-целями выше).
2. Добавить имя в `mixins.oculus.json` (`client[]`; `sky.` для SunMoonToggle).
3. `clean compileJava reobfJar --no-daemon`; деплой oculus-mc1.12.2-0.1.jar.
4. Проверка в клиенте: солнце/луна выключаются по пайплайну; far-plane
   соответствует OptiFine; бобинг/тошнота на modelview (не ломает шейдерпак).

Это НЕ закрывает Кластер A/C/D/E — только B (небо/проекция) + fidelity камеры.
