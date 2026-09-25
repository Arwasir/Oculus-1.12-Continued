# Agent handoff

## Текущая задача

Проверить shadow-террейн в клиенте.

## Статус

`built+deployed, unverified` — собрано 2026-09-12 (`clean compileJava reobfJar`,
BUILD SUCCESSFUL, те же 97 предсущ. варнингов; refmap FogColor цел),
развёрнуто active 17:35:55 (require=1 на 3 инъекциях MixinSodiumWorldRenderer
из архива 0912c; сессия 17:20 на сборке 17:19 чистая: 45 entered, 0 failures,
1282 персистит image-neutral; открытые вопросы Q1–Q5 — в
docs/questions-for-architect.md).
Архив `I:\MINECRAFT_MODS\archives_by_another_ai\Oculus-1_12_-fixed-0912b.zip`:
сверен построчно — `MixinLevelRenderer` и `AdvancedShadowCullingFrustum`
идентичны нашим (diff 0), весь дельта-архив — 3 ханка `ShadowRenderer`
(делегат-каст, отсутствие init, отсутствие return); архив как есть разворачивать
НЕЛЬЗЯ (краш 15:46 + шторм NPE вернутся). Сессия 16:44-16:51 на сборке 16:40:
чистый конец, 7 паков, shadow-проход идёт (74 entered, terrain=true),
`shadow terrain pass failed` 0, NPE 0, shadow `mvT=(0,0,0)`.
В игре НЕ проверено.
Дополнительно в этой сборке: чинен краш 15:46 (`ClassCastException` в
`createShadowFrustum:347` — убран двойной каст к `Matrix4fAccess`, конвертация
идёт через `copy().getDelegate()`; `MixinMatrix4f` мёртв и незарегистрирован —
не регистрировать, его `@Shadow m00..m33` не резолвятся).
NPE 16:15 (`visibleBlockEntities` никогда не инициализировался — теперь сброс
на кадр тени; шторм NPE, рвавший setupTerrain пополам, убран).
Применён разбор другого агента: `return holder` после `CullEverythingFrustum`
(был пропуск против апстрима); его пункт про dp0/dp1/dp2-assert'ы к нашему
дереву неприменим — блок уже закомментирован (`AdvancedShadowCullingFrustum:246-262`).
Архив другого агента локально не найден — его правки наложены по описанию поверх
нашего дерева (делегат-фикс и init уже были здесь).

## Что развёрнуть

`.\gradlew.bat clean compileJava reobfJar --no-daemon`, затем только
`build\libs\oculus-mc1.12.2-0.1.jar` (+ `.bak-yyyyMMdd-HHmm` старого).

## Что проверить первым запуском

Один прогон, день, Complementary:

1. Террейн освещён, чёрной ближней зоны нет.
2. F3: `Shadow Terrain:` показывает дистанцию, а не `(unavailable)` — строка
   теперь присваивается реально.
3. Навести крестик на блок: пламя факела и частицы сохраняют альфу.
4. Солнце без прямоугольного шва.

Kill: если чёрная зона осталась и её радиус по-прежнему равен shadowDistance —
проход не отработал, смотреть `[Oculus] shadow terrain pass failed` в логе.
Если радиус изменился — проход работает, дело в содержимом карты.

## Живые треды

- Вода BSL (translucent-программа без sodium-юниформов)
- Яркие мобы после reload (`DEAD reload-race` снят как преждевременный)
- `require = 0` на 70 инъекциях

## Незакрытая уборка

Пробы `[SHADOW]`, `[MVVALS]`, `[SOLIDSTATE]`, `[BUILDSTAMP]`, `[SHADOWPROG]`,
`[CHUNKLOC]` помечены TEMPORARY. Снести после подтверждения.

## План 2026-09-13 вечер (по разбору architect-handoff-full.md + свои проверки)

Deployed 17:50:17: NORMALVIEW (`normalM*0.5+0.5` вместо store, только
GBUFFER_SOLID) + DRAWPROG (draw-time CURRENT_PROGRAM+FBO+VAO 1/300) + форсы
lmforce/glcolor/camerapos-live. Остальное DEBUG_*=false.

### Шаг 0 — один запуск, два ответа (БЕЗ переключения паков, ДНЁМ, Complementary)

Протокол: рестарт → мир 30с → скрин + лог-probe `[DRAWPROG]`, `[FINALVIEW]`,
`[BUILDSTAMP]`. Kill-матрица:
- DRAWPROG drawn==16 + террейн NORMAL-MAP COLORS → расширенный блок ЖИВ (§1
  архитектора DEAD; дальше хвост: darkness=регистр `() -> 0.0F` как у форка,
  затем NaN/GGX).
- DRAWPROG drawn==16 + террейн ЧЁРНЫЙ → normal=0 → расширенный блок МЁРТВ →
  чинить свитч (дескриптор совпал, defaultRequire=1 зарегистрирован → остаются
  порядок/врайтер, шаги §1.3–1.4).
- DRAWPROG drawn==OTHER → опознать владельца по хендлу ([TERRAIN PROG] маппит
  16=terrain/19=water), чинить бинд между begin и multidraw.
- 先 BUILDSTAMP сверка ПЕРЕД трактовкой скрина (урок 14:27–14:38 stale).

### Шаг 1 — что из архитектора принято / оспорено (не молча)

- ПРИНЯТО: §1 как ведущая гипотеза (согласуется с BSL-контролем, ночью,
  Fact D `NdotLM=0`); §2.2 перенести дамп за Overrides; §2.3 копии дампов в
  сторону; §5.3 починить ридбек (ALT-эпохи); §5.5 кампания require=1 (наша же
  линейка); §3.3 shadow-программа сущностей (после стабильного террейна);
  §4.2 развести beginHand/beginTranslucents (статика, без проб); §5.2 конвенция
  shadowModelView (статика); §5.4 whitePixel/availability как queued.
- ОСПОРЕНО с доказательствами: §3.2(a) `@Shadow` pitch/yaw СУЩЕСТВУЮТ (source
  SodiumWorldRenderer:58 + javap жара, 0 ошибок + свапы verified 18:13) —
  НЕ удалять; §4.1 «FORKCLIP не применился» — лог `[FORKCLIP] replaced x17,
  NOT FOUND 0`, таргет-строка есть в дампе vsh:448 — НЕ снимать; §2.1
  «вставки перезаписываются» — наши вставки с `return`, premise неверен
  (но house style «только замена store» принят).
- Relictium issues: локально НЕТ (issue-шаблоны пустые, CHANGELOG 0 байт,
  TODO только PBR-врайтеры; git log — ребренд/сборка). НО дерево грязное
  (чужие правки MultidrawChunkRenderBackend/ChunkProgram/DefaultModelVertex-
  Formats/ChunkRenderShaderBackend + логи) — перед следующей сборкой
  relictium-ith уточнить у юзера, чей дебаг и что с ним делать (НЕ откатывать
  молча).

### Шаг 2 — дальше по вердикту шага 0

1. Нормали живы → снять NORMALVIEW, зарегистрировать darkness 0.0F
   (форк-стиль), снять glcolor-force → смотреть день. Затем lmforce снять →
   смотреть. Затем H1 вернуть (только после (a)-невалидности: поля есть).
2. Нормали мертвы → порядок (PipelineManager:61-67 reload-цепь уже выверена —
   pipeline→флаг→setWorldAndLoadRenderers→initRenderer) → врайтер
   XHFPModelVertexBufferWriterNio:80-139 (deferred-заполнение квадов).
3. Затем по порядку архитектора 5→8 (вода, sun-convention, shadow-террейн
   последним), 1282 — фоном.

### 1.12 vs 1.16 для связки Sodium+Iris (зафиксировано)

- Нет MatrixStack (чтение GL-стека), fixed-function матрица лайтмапа юнита 1
  ((v+8)/256 при каждом дрове, EntityRenderer:852) → шов замены uniform'ом
  (промах = ZERO, не identity); main-depth = renderbuffer (несэмплируемый →
  своя depth-текстура); LWJGL2 (нет DSA/геттеров матриц, константы литералами).
- Relictium: базовые форматы только HFP(20B)/SFP(32B) + MODEL_OFFSET; extra
  (normal/tangent/midTex/blockId/midBlock) — только инъекцией под гейтом
  `shouldUseExtendedVertexFormat` (3 точки: тип вершины, multidraw-биндинги,
  oneshot) — главная 1.12-специфичная хрупкость; в современном Sodium таких
  гейтов для Iris нет. `begin(pass)` делегирует как в модерне.
- Пак ожидает OptiFine-эру fixed-function (gl_TextureMatrix и др.) — лоадер
  эмулирует больше легаси-состояния, чем на 1.16+.

## 2026-09-23 22:10 — точка возобновления

**Развёрнуто**: build 22:03:56 (jar 3029154), config-GUI + новый зонд solid.

**Корневая находка этого среза**: все предыдущие normals/FINALVIEW-зонды были
no-op — анкор стоял ВНУТРИ DoLighting() (void), eturn выходил только из неё,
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

