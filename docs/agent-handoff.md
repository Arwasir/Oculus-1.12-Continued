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
