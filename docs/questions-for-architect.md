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
