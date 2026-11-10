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
