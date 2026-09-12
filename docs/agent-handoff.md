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
