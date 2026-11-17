# План: теневой проход и атрибуты чанков — по modern Iris/Oculus

Дата: 2026-11-16. Статус: план, код не начат (кроме уже развёрнутого фикса матрицы, см. §2.1).
Референс: `I:\MINECRAFT_MODS\Oculus` (Oculus 1.20.1) и `I:\MINECRAFT_MODS\Iris`; OptiFine 1.12.2 —
только там, где нужен контракт самой 1.12.2 (block id, `mc_Entity`, `mc_midTexCoord`), а не
устройство прохода.

Статус-слова: implemented / partially implemented / parsed only / compiled only / unverified /
verified <дата> / DEAD <что опровергнуто>.

---

## 1. Принцип

Тени порта должны повторять **структуру modern Iris/Oculus**, а не OptiFine:

| Аспект | OptiFine 1.12.2 | Iris/Oculus modern | Что берём |
| --- | --- | --- | --- |
| Матрицы пака в теневом проходе | грузятся в GL-стек, шейдер читает встроенные | проход передаёт свои матрицы в chunk-шейдер явно; `gl_ModelViewMatrix` переписывается в юниформу | **Iris**: per-pass матрицы, без чтения GL-стека |
| Атрибуты чанков | `SVertexBuilder` (56 байт) в общем вершинном формате | Iris расширяет формат Sodium: `XHFPModelVertexType`, stride 40 | **Iris** по форме, **OptiFine** по значениям (id блоков) |
| Структура прохода | `ShadowMap.render` | `ShadowRenderer.renderShadows` | Iris |
| Culling | box/distance | `AdvancedShadowCullingFrustum` / `Reversed…` (+`voxelDistance`) | Iris — уже сделано (C-01) |
| `gbufferModelView` в тенях | камерная (переустанавливается) | камерная | совпадает |

Правило: если код modern и OptiFine расходятся в **механике**, берём modern; если расходятся в
**данных** (что такое `mc_Entity.x`, в каких единицах `mc_midTexCoord`), берём 1.12.2-контракт,
потому что паки написаны под него.

---

## 2. Что уже сделано и что этим планом заменяется

### 2.1. Развёрнуто 2026-11-16 (`compiled only`, в клиенте не проверено)

`iris_ModelViewMatrix` в теневом проходе = shadow model-view (`ShadowRenderingState.getShadowModelView()`
+ ветка в `IrisChunkProgram.setup`). Причина: 15 паков строят теневую геометрию от
`gl_ModelViewMatrix` (Sundial `Shadow.vert:70`+`:125`, Mellow `shadow.vsh:499`/`:552`, Bliss, photon,
Noble, Reverie, Shrimple, Solas, superDuperVanilla, Aurora, RenderPearl).

**Этот фикс войдёт в S-1 как частный случай**: глобальный флаг `ShadowRenderingState` в chunk-программе
заменяется на матрицу, приходящую из самого прохода (как `IrisChunkShaderInterface.setModelViewMatrix`
в modern).

### 2.2. `DEAD`

- «const-директивы из include не доходят до `PackShadowDirectives`» — опровергнуто
  (`sourceProvider` уже разворачивает include; 1024 у Sildur's — сохранённая опция пака).
- Зонд `[SHADOWBAND]` (2026-11-16) показал: у всех паков масса глубин появляется **уже после
  террейна** (`stage=terrain`), сущности добавляют ≤0.03 % — ванильный путь сущностей карту не портит.

---

## 3. Расхождения порта с modern (verified по коду обеих сторон)

| # | Область | Порт 1.12.2 | Modern Oculus 1.20.1 | Влияние |
| --- | --- | --- | --- | --- |
| G-1 | near/far теневой проекции | `PackShadowDirectives:64-65` `nearPlane=-100.05f`, `farPlane=156.0f` | `PackShadowDirectives:63-64` `0.05f`, `256.0f`; отрицательные значения резолвятся против DH render distance (`ShadowRenderer:442`) | глубина, точность, ацне |
| G-2 | матрица для chunk-шейдера | глобальный `CapturedRenderingState` + флаг теневого прохода | `IrisChunkShaderInterface.setModelViewMatrix/setProjectionMatrix` (`…:136-168`) — из одной матрицы выводятся ещё `iris_ModelViewMatrixInverse` и `iris_NormalMatrix`; вызывает рендер чанков (код Sodium-версии Oculus в локальном дереве отсутствует, см. §7) | корректность при любом порядке проходов |
| G-3 | `mc_Entity` / `mc_midTexCoord` в чанках | **нет в формате**: `MultidrawChunkRenderBackend:188-204` включает POSITION/COLOR/TEX/LIGHT + MODEL_OFFSET; `ChunkMeshAttribute` = POSITION, COLOR, TEXTURE, LIGHT, NORMAL, TANGENT | `XHFPModelVertexType` (stride 40): `MID_TEX_COORD@20`, `TANGENT@24`, `NORMAL@28`, `BLOCK_ID@32`, `MID_BLOCK@36`; `IrisChunkMeshAttributes` | трава/листва/вода/лава не имеют материала; `istopv` всегда 0 |
| G-4 | единицы `mc_midTexCoord` | атрибут не подаётся вовсе | `SodiumTransformer.replaceMidTexCoord(..., textureScale)` — mid-tex масштабируется тем же `textureScale`, что и `gl_MultiTexCoord0` | сравнение `gl_MultiTexCoord0.t < mc_midTexCoord.t` |
| G-5 | `gl_Vertex` в чанках | camera-relative world (`iris_Pos*u_ModelScale + iris_ModelOffset`) | абсолютный мир (`_vert_position + u_RegionOffset + chunk_offset`) | паки прибавляют `cameraPosition`; в порте это тоже корректно, но требует проверки на паках, которые НЕ прибавляют |
| G-6 | `at_tangent`/`at_midBlock` | слоты 6/9 объявлены, данных нет | в формате XHFP | normal mapping и `at_midBlock.w` (blocklight) |
| G-7 | shadowcomp/DH/`HIGHER_SHADOWCOLOR` | `ShadowCompositeRenderer` есть; `HIGHER_SHADOWCOLOR` отклоняет пак | см. `FeatureFlags` | паки с 8 shadowcolor-буферами |

---

## 4. Работы

### S-1. Матрицы прохода в chunk-шейдере (архитектура Iris) — приоритет 1

**Цель:** chunk-программа получает матрицы от того прохода, который её использует. Никаких
глобальных флагов.

Реализация 2026-11-16 (`compiled only`): Relictium не меняется. Матрицу публикует сам проход —
`RenderGlobalLevelRenderer.renderChunkLayer` (у него есть pose stack прохода) кладёт model-view в
`net.coderbot.iris.pipeline.PassMatrices` на время своих chunk-отрисовок и очищает в `finally`;
`IrisChunkProgram.setup` берёт её оттуда, а при отсутствии — камерную `CapturedRenderingState`
(путь gbuffer и всех прочих проходов). Это повторяет контракт modern:
`IrisChunkShaderInterface#setModelViewMatrix(poseStack)` — проход отдаёт матрицу, шейдер не знает,
какой это проход. 1.12.2 не может передать её аргументом, потому что Sodium-порт рисует чанки через
`RenderGlobal#renderBlockLayer` — ванильный метод без матрицы.

Осталось:
1. Проверить в клиенте, что фикс держит все 11 паков.
2. Позже (если понадобится) публиковать так же projection/MVP, чтобы убрать `MixinGameRendererContext`
   и оставить один источник матриц.

**Критерий:** Sundial/Mellow/Bliss/photon/Noble/Reverie/Shrimple/Solas/superDuperVanilla/Aurora/
RenderPearl — тени не зависят от камеры; `[SHADOWMVP]` сходится ≤1e-6.

### S-2. Формат чанк-вершин с атрибутами Iris — приоритет 1

**Цель:** `mc_Entity`, `mc_midTexCoord`, `at_tangent`, `at_midBlock` реально приходят в шейдер.

1. Расширить `ChunkMeshAttribute` (Relictium) значениями `BLOCK_ID`, `MID_TEX_COORD`, `MID_BLOCK`,
   `NORMAL`/`TANGENT` (по образцу `IrisChunkMeshAttributes`).
2. Добавить эти элементы в используемый `ChunkVertexType` (по образцу `XHFPModelVertexType:16-26`):
   `MID_TEX_COORD` u16×2, `TANGENT` i8×4, `NORMAL` i8×3, `BLOCK_ID` i16×2, `MID_BLOCK` u8×4;
   пересчитать stride.
3. Мешер: на каждый квад писать mid-tex (середина UV спрайта) и block id (см. S-3);
   `at_midBlock` = смещение вершины в блоке (для colored lights).
4. Привязки: привести `IrisChunkShaderBindingPoints` (порт: NORMAL=5, TANGENT=6, MID_TEX_COORD=7,
   BLOCK_ID=8, MID_BLOCK=9) и `MultidrawChunkRenderBackend.createRegionTessellation` к одному списку;
   сейчас тесселяция включает только 4 атрибута.
5. Трансформер: перенести приём modern `SodiumTransformer.replaceMidTexCoord` — `mc_midTexCoord`
   подставляется как `iris_MidTex`, уже умноженный на `textureScale`, чтобы сравнение с
   `irex_TexCoord * u_TextureScale` было в одних единицах (G-4).
6. Проверить, что неактивные атрибуты не ломают VAO: включать массив только если локация >= 0.

**Критерий:** `[ATLAS BIND]` печатает включённые массивы VAO и локации 0..N; на BSL/Complementary
трава и листва визуально качаются, у воды/лавы работает материал; у Sundial `mc_midTexCoord` не нулевой.

### S-3. Значения `mc_Entity` — 1.12.2-контракт — приоритет 1

1. `BlockContextHolder.set`: `getOrDefault(state, -1)` заменяется на
   `block.properties → Block.getIdFromBlock(state.getBlock())` (fallback), чтобы блоки вне
   `block.properties` не получали `-1`.
2. `mc_Entity.x` = id из `block.properties` (пак), `mc_Entity.y/z` — по контракту 1.12.2:
   `y` = 0 для обычных блоков (metadata — отдельный вопрос, см. ниже), `z` — metadata.
   Современный Iris использует упакованный material (`POSITION_MATERIAL_MESH.w`), но паки читают
   именно `mc_Entity`, поэтому отдаём `mc_Entity`.
3. Проверить, что id считаются на этапе сборки меша (в фоне), а не в рендер-потоке.

**Критерий:** `[MATID]` на траве/воде/лаве даёт ожидаемые пары (`10004`, `10008`, `10068`), у BSL
`blockID` в gbuffer и в тенях совпадает.

### S-4. Теневая проекция по modern — приоритет 2

1. `PackShadowDirectives`: `nearPlane = 0.05f`, `farPlane = 256.0f` (G-1); отрицательные значения
   резолвятся как `-renderDistance` (см. modern `ShadowRenderer:442`), а не как «оставить как есть».
2. Сверить `ShadowMatrices.createOrthoMatrix` с modern (порядок аргументов, отсутствие лишних
   множителей); отдельный unit-тест на известные векторы уже есть — расширить случаем
   `near=0.05, far=256, hpl=160`.
3. Проверить `intervalSize`-снап `createModelViewMatrix` против modern (2.0 по умолчанию).

**Критерий:** `[SHADOWX] pj=` совпадает с матрицей, посчитанной по формуле modern; у Sildur's
полоса глубин смещается предсказуемо, а не «случайно».

### S-5. Порядок и состав теневого прохода — приоритет 2

Сверить с modern `ShadowRenderer.renderShadows` (`:381…:567`): MV → ortho → terrain (459) →
entities (503) → translucent (534) → mipmaps (551) → composite (567). В порте сейчас:
terrain → `[SHADOWBAND]` → entities → block entities → translucent → mipmaps → restore → composite
(`ShadowRenderer:1359-1443`). Задачи:

1. Решить, где должны идти block entities относительно entities (modern: `renderBlockEntities`
   вызывается из того же места, что и entities — проверить и выровнять).
2. `shadowTerrain=false` / `shadowTranslucent=false` — убедиться, что при выключенном террейне
   карта чистится и `shadowtex1` копируется корректно.
3. `generateMipmaps` — только если пак запросил mipmap-фильтрацию (`SamplingSettings`).

### S-6. Feature flags и паки, которые сейчас отклоняются — приоритет 3

`HIGHER_SHADOWCOLOR` (8 буферов), `SEPARATE_HARDWARE_SAMPLERS`, `SSBO`, `CUSTOM_IMAGES`,
`COMPUTE_SHADERS`, `PER_BUFFER_BLENDING`, `BLOCK_EMISSION_ATTRIBUTE`, `ENTITY_TRANSLUCENT`.
Это отдельные карточки B-xx; в этом плане только фиксируем, что отказ идёт из `FeatureFlags`
и что S-2 (атрибуты) закрывает `BLOCK_EMISSION_ATTRIBUTE` частично.

### S-7. Уборка и проверка — сквозная

1. После S-1/S-2 удалить `[SHADOWBAND]` (два readback на окно) и `[SHADOWPNG]`, оставив
   `[SHADOWCULL]`/`[SHADOWMAP]` (по одной строке на пайплайн/5 c).
2. Матрица приёмки по пакам (см. §5).
3. Обновить `docs/evidence-log.md` и `docs/agent-handoff.md` после каждого среза.

---

## 5. Матрица приёмки (один прогон, все паки)

| Пак | Что проверяем | Ожидание |
| --- | --- | --- |
| BSL v10.1.8 | регрессия | тени `verified 2026-11-15` не хуже; трава/листва качаются |
| Complementary U/R | регрессия | то же; вода/лава материалы |
| Sundial Lite | камера | тени не вращаются; `[SHADOWGRID] nothing` < 5 |
| Mellow v3.5 | камера | waving в тенях и в gbuffer согласован |
| Pastel | камера | тени не вращаются |
| Sildur's 1.541 | ацне | нет «блоков целиком в тени»; `shadowMapResolution` = значение опции пака |
| Solas V3.9 | общий | нет ложных теней; `[SHADOWCULL] state=REVERSED` |
| photon/Reverie/Shrimple/Bliss/Noble/Aurora/E-LITE | регрессия | без новых артефактов |

Журнал прогона: `[SHADOWCULL]`, `[SHADOWMAP] stage=terrain/final hist`, `[ATLAS BIND]` (с включёнными
массивами), `[MATID]`, `[CHUNKMV]`.

---

## 6. Порядок и зависимости

1. **S-1** (матрицы прохода) — сначала, потому что S-2 меняет формат и удобнее проверять матрицы на
   текущем формате.
2. **S-2 + S-3** вместе — атрибуты без значений бессмысленны; проверяются одним прогоном.
3. **S-4** (near/far) — после S-1/S-2, чтобы не смешивать причины при разборе ацне.
4. **S-5** — косметика прохода, после стабилизации картинки.
5. **S-6** — отдельные карточки.

Каждый срез: один билд Oculus (+ Relictium для S-1/S-2), деплой `oculus-mc1.12.2-0.1.jar` и
`relictium-1.2.0.jar` (только reobf, не `-all`/`-dev`), один прогон в клиенте, `log-probe`.

---

## 7. Что требует проверки по референсу до кода

- Точные значения binding points modern Iris (в порте 5..9; в modern формат другой — сверить,
  чтобы не унаследовать коллизию с `ChunkShaderBindingPoints`).
- Есть ли в modern `at_midBlock` семантика `w` (blocklight), которую паки читают в 1.12.2
  (Mellow `shadow.vsh` читает `at_midBlock.w`).
- Разрешение отрицательных `shadowNearPlane`/`shadowFarPlane` в modern (`DHCompat.getRenderDistance`)
  и его аналог без DH в 1.12.2.
