# Вопросы архитектору — срез 2026-09-12 вечер

Сборка в игре: `oculus-mc1.12.2-0.1.jar`, deploy **17:35:55** (frustum-fallback +
init `visibleBlockEntities` + delegate-фикс + `return holder` + **require=1** на
трёх инъекциях `MixinSodiumWorldRenderer`).Архивы другого агента:
`I:\MINECRAFT_MODS\archives_by_another_ai\Oculus-1_12_-fixed-0912{b,c}.zip` —
сверены построчно; единственная годная дельта 0912c — require=1 (портирована).

## Факты сессии 17:20–17:24 (сборка 17:19, require=0)

- Чистый конец, 0 крашей, 0 `MixinApplyError`, джар правильный (reobf, не `-all`).
- 11 паков по порядку: Unbound → BSL → Reimagined → Unbound×5 → Sildurs → Unbound.
- `[SHADOW]` entered 45, `ent=true terrain=true` всегда; halfPlane 256/128/110.
- `shadow terrain pass failed` 0, `shadow frustum construction failed` 0, NPE 0.
- Компиляция шейдеров: только варнинги `C7533` (`ftransform`/`gl_TextureMatrix`
  deprecated) и `C7555` (`attribute` deprecated); линковка: `Vertex info`, без ошибок.
- Uniform-варнинги `GlProgram: No uniform exists with name:` (повторяются каждый
  reload, все паки):
  - `sodium:chunk_shader_for_gbuffers_water` — 9 имён ×17:
    `u_ModelViewProjectionMatrix u_BlockTex u_LightTex u_ModelViewMatrix
    u_ProjectionMatrix u_ChunkOffset u_CameraPosition u_WorldTime u_FrameTimeCounter`
  - `sodium:chunk_shader_for_shadow` — те же 8 `u_` +
    `iris_ModelViewMatrix iris_NormalMatrix gbufferModelViewInverse`
  - `sodium:chunk_shader_for_gbuffers_terrain` — те же 8 `u_` + `iris_ModelViewMatrix`

## Q1. GL 1282 на gbuffer/composite (главное, нужен разбор)

`[TERRAIN FB]` `drawFb=318 status=0x8cd5 ... curProg=153 ... err=1282`, следующий
кадр тот же fb с `err=0` (чередование 0/1282, ×70). `[COMPOSITE] err = 1282`
100+ вперемешку с `err = 0`. `[FINAL] err = 0` всегда. `err=1281` ни разу.
Зонд читает `glGetError` ПОСЛЕ прохода — точку первого сбоя не знаем; ошибка
потребляющая (первый вызов забирает), так что чередование 0/1282 согласуется с
ОДНИМ постоянным источником.
Вопрос: какой вызов в последовательности gbuffers/composite на compat-профиле
даёт `INVALID_OPERATION` каждый второй кадр? Мои кандидаты (не проверены):
`glDrawBuffers` с `0x8ce0`, блит main-depth (renderbuffer, несэмплируемый),
DSA-стиль bind-then-operate с расхождением tracked-vs-raw. Куда вставить точки
биссекции (`CompositeRenderer.renderAll`, `DeferredWorldRenderingPipeline`)?
Ограничение: пользователь запретил новые пробы без явного повода — считать этот
вопрос поводом или искать статически?

## Q2. Солнце под землёй при работающей VL

VL на ULTRA впервые заработала — карта теней заполняется (проход пишет глубину).
Исключено: `ShadowMatrices.createModelViewMatrix` дословно = fork (translate
0,0,-100; XP 90°; ZP `skyAngle*-360`; XP sunPath; snap; инверсий Y нет —
сверено через iris-ref, апстрим-дерево недоступно); `CelestialUniforms` = upstream
(проверка другого агента). Кандидат другого агента (`createShadowModelView`)
убит совпадением с форком.
Вопрос: куда дальше — знак `shadowLightVector` (но он только для culling),
аплоад `sunPosition` для `gbuffers_sky` (сравнить fork `ShadowUniforms` vs наш),
или pack-side? Зацепка: в water-программе отсутствуют `u_WorldTime` и
`u_FrameTimeCounter` (см. варнинги) — если pack считает позицию солнца от них,
это бьёт и по воде, и по небу?

## Q3. Вода BSL невидима (translucent-тред)

Наш `SodiumTerrainTransformer` инжектит `u_ModelViewProjectionMatrix`,
`iris_ModelViewMatrix`, `iris_NormalMatrix`, `iris_LightmapTextureMatrix`,
`u_ModelScale`, `u_TextureScale` — но в скомпилированном
`chunk_shader_for_gbuffers_water` НЕТ ни одного из `u_`-имён (все 9 — в варнингах).
При этом terrain с тем же набором варнингов РИСУЕТСЯ. `u_BlockTex`/`u_LightTex`
на sodium-пути не предоставляет никто (у нас и у форка `iris_BlockTex`/
`iris_LightTex` = -1; `u_BlockTex` — только non-sodium путь в `ProgramBuilder`).
Вопрос: вода — это отсутствие юниформов или отсутствие бинда сэмплера атласа?
Что сравнить: какие sampler-имена использует патченный BSL `gbuffers_water.fsh`
(`patched_shaders` хранит только последний пак!) vs что биндит sodium-программа
для TRANSLUCENT (fork `OculusRelictiumChunkProgram:59-80 bindSamplers` vs наш
`IrisChunkProgram`). Как снять patched water, не потеряв текущий пак?

## Q4. Срез чанков позади камеры (вердикт — за запуском)

require=1 задеплоен 17:35:55. Реликт-источник сверен до деплоя:
`updateChunks:188`, чтение `lastCameraX:218` (GET, ordinal 0 ✓),
`drawChunkLayer:256` ✓. Подводный камень: `@Shadow` объявляет
`lastCameraPitch/lastCameraYaw`, которых в `SodiumWorldRenderer:57` нет
(только X/Y/Z) — сейчас не падает; вопрос, влияет ли строгость require на
резолв `@Shadow` (по идее нет, require — про inject-точки, но отметить).
Два исхода (оба информативны): игра стартует → свап применяется, срез искать
в другом месте (ГДЕ? кандидаты нужны от тебя); `MixinApplyError` с именем
инъекции → править дескриптор под текущий Relictium (ordinal? opcode?),
назад в 0 не возвращать.

## Q5. Мелочь: F3 `Shadow Terrain`

`debugStringTerrain` теперь присваивается реально, но подтверждения скрином нет
(F3 в лог не пишется — `Shadow Terrain` в логе 0 закономерно). Нужен скрин F3
днём на Complementary: дистанция vs `(unavailable)` vs `(failed: ...)` vs
`(no frustum)` vs `(fallback ...)`.

## Что не предлагать заново (DEAD/verified)

`DEAD F1` (биндинги 5–9 уже есть, миксины зарегистрированы); `DEAD V-chain`
(`-R*C` дважды вычитает `|C|`); `DEAD lmcoord-tract` (факел мёртв + небо 15);
`DEAD 1281/1282-как-причина` снят частично — 1282 персистит как индикатор, но
картинку не ломает напрямую (FINAL всегда 0); reload-race `DEAD` снят как
преждевременный; NPE шторм убит init-ом (0 с 16:40); краш 15:46 убит
делегат-фиксом (`MixinMatrix4f` мёртв, не регистрировать).

## Q6 (2026-09-13, сессия constant-vs-textured): что не могу найти/проверить

### Контекст одной строкой

Complementary-террейн: тексель жив (TEXELVIEW), аккумулятор серый ~0.48
(FINALVIEW-ридбек), хвост `*= pow2(1-darkness)` + `+= highlight` доводит до 0.
Чистый билд = чёрный днём. Форсы: lmforce(240)+glcolor(white)+camerapos-live.
`[TERRAIN PROG]` 30/30: SOLID/CUTOUT/CUTOUT_MIPPED → handle 16, линк чист.
Константные патчи (green/magenta/darkness/lmCoord-view) в лог вшиваются
(`inserted`), но экран показывает текстуру. DISCARD-ALL убрал террейн полностью
=> программа 16 единственный рисовальщик. Парадокс: константа не видна.

### Что проверено (файлы+строки, не повторять)

- Дампы `patched_shaders/105_*` = PRE-Overrides (пост-трансформер): vsh:448
  оригинальный клип (форк-клип применяется позже строковой заменой в
  `IrisChunkProgramOverrides.createVertexShader:89-98`), vsh:155 форс 240,
  fsh:650 `color.rgb *= finalDiffuse`, fsh:777 store, fsh:379 skyColor-цепь,
  fsh:652 darkness-хвост. Проверено чтением 15:11-дампа (mtime 15:11:47).
- Единственный создатель terrain-программ:
  `IrisChunkProgramOverrides.createShader:274-325`, кэш `programs` по
  `IrisTerrainPass`; `getProgramOverride:333-356` маппит SOLID/CUTOUT/
  CUTOUT_MIPPED→GBUFFER_SOLID. Второго пути сборки нет (grep
  `getTerrainFragmentShaderSource` — только Overrides:131,194).
- Ридбек-зонд читает ПРАВИЛЬНУЮ текстуру: `[TERRAIN FB] attachedTex==
  colortex0Main` (15:11:01 drawFb=318 tex 80==80; 15:11:50 65==65), err=0,
  drawBuf0=GL_COLOR_ATTACHMENT0, viewport полный, colorMask все true.
- Uniform SET террейна полон vs форк (наш `SodiumTerrainPipeline:141-148`,
  `CommonUniforms:50-130`): screenBrightness/eyeBrightness(ivec2)/Smooth/rain/
  wetness/skyColor/fogColor/far/eyeAltitude/HardcodedCustom + матрица PER_FRAME
  (`BuiltinReplacementUniforms:28-36`). Сырые атрибуты 0..240 SHORT (mc-source:
  World:979 `<<20|<<4`, EntityRenderer:852 матрица (v+8)/256).
- Пак не гардит darkness (`mainLighting.glsl:574` голый вызов); форк хардкодит
  `() -> 0.0F` (`ProgramBuilder:1084-1087`); наш `externallyManagedUniform`
  лишь кладёт имя в мапу (`ProgramUniforms:380-384`), никто не аплоадит.
- Relictium multidraw: `MultidrawChunkRenderBackend.render:371-417` bind'а
  программы НЕ делает (bind только в `ChunkRenderShaderBackend.begin:93-123`).

### Что НЕ могу найти (нужна помощь)

1. **Кто рисует текстуру, если программа 16 выводит константу?** Разводка
   bind(16)→multidraw чиста на бумаге. Подозрение: DSA bind-then-operate
   оставляет FBO/texture bound (известный рассинхрон), либо порядок
   begin-bind vs backend-select в `MixinChunkRenderShaderBackend:172-204`
   (наш HEAD-хук ставит activeProgram=override, тело backend'а биндит).
   Залит DRAWPROG-зонд (deployed 15:40:19,
   `MixinMultidrawChunkRenderBackend`: draw-time CURRENT_PROGRAM+FBO+VAO 1/300)
   — смотри его первым делом.
2. **UNIVAL NOLOC-флипы**: skyColor live→NOLOC между сессиями при том же паке
   (`IrisChunkProgram:261-301`, one-shot per NAME — имя общее на пересборки
   паков!). Не трактовать NOLOC без привязки к хендлу.
3. **0.48-neutral**: что даёт ровно нейтрально-серый центр при любом времени
   суток? Не сходится ни с одной веткой DoLighting (все цветные). Может, это
   CLEAR-цвет/предыдущий кадр ping-pong MAIN/ALT (в [TERRAIN FB] видны эпохи с
   ALT attached: drawFb 323/62)? Проверь flip-семантику `renderTargets.get(0)`
   (getMainTexture vs getAltTexture: кто current для composite vs readback?).
4. **Ночь vs день**: все «текстурные» скрины — ночь + lmforce-fullbright
   (ожидаемо серые!), чёрные — день. Убийца зависит от времени суток:
   кандидаты sunVisibility2→shadowTime→GetShadow по H1-пустой карте (entities-
   only) + хвост. Проверь что сэмплит GetShadow при пустой карте (clear value?)
   и чему равен shadowMult днём при lmforce.

### Подсказки где смотрел (чтобы не дублировать)

- `105_gbuffers_terrain_sodium.fsh:514-653` DoLighting целиком (lightmapXM,
  591 `shadowMult *= max(NdotLM*shadowTime)`, 638 scene, 648-652 хвост);
  `program/gbuffers_terrain.glsl:54` (`glColor=glColorRaw`), `:22` varying;
  BSL-контроль (`BSL_v8.4.01/program/gbuffers_terrain.glsl:138,476`) — BSL
  светится тем же движком.
- UNIVALS: modelScale=4.88e-4, textureScale=3.05e-5 (константы кодировки,
  BSL доказывает корректность); cameraPosition был (0,0,0) через трекер,
  переведён на live-риды (`CameraUniforms`, deployed 02:02:58).
- H1 gate `ShadowRenderer.IRIS_SHADOW_TERRAIN_ENABLED=false` активен (тени
  террейна выключены диагностически); F3 Shadow Terrain (unavailable).
