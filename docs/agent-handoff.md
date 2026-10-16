# Agent handoff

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

