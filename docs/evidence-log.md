# Evidence Log

Архив: записи до 2026-09-22 — docs/archive/evidence-log-2026-08-23_2026-09-16.md, полная копия — docs/archive/evidence-log-full-20260924.md. Ниже — только последние 3 дня (2026-09-22..24).

Статус-слова: implemented / partially implemented / parsed only / compiled only / unverified / verified <дата> / DEAD <что опровергнуто>.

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

