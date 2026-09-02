# Render Pipeline Architecture — Vanilla 1.12.2 vs. Modern Iris vs. Fork (`net.oculus`) vs. Our Port

> Purpose: a static (no-game-load) reference for the Oculus/Iris 1.12.2 Forge port.
> Built from: decompiled MCP 1.12.2 source, the modern Iris tree (`I:\MINECRAFT_MODS\Iris`),
> the working fork `I:\MINECRAFT_MODS\Oculus\oculus-1.12.2` (package `net.oculus`, "Port from Iris 1.16.5 ShadowRenderer"),
> and our port `I:\MINECRAFT_MODS\Oculus-1.12_` (package `net.coderbot.iris`).
>
> Status vocabulary: `implemented` · `partially implemented` · `parsed only` · `compiled only` · `unverified` · `verified <date>` · `DEAD <what>`.

---

## 0. TL;DR — the "basic thing" we were missing

The shadow pass in our port renders entities with **no shadow gbuffer program bound** and via a **raw `rm.renderEntityStatic` loop** instead of the vanilla `renderGlobal.renderEntities(...)` loop. The working fork does three things our port does not:

1. **Binds the shadow gbuffer program** for entities (flag-gated by `ShadowRenderingState`).
2. **Drives entities through the vanilla `renderEntities` loop** (which sets `staticPlayerX/Y/Z`, the RenderManager render position, and handles first-person player exclusion / passengers correctly) — gated by `RenderManagerMixin` + `ShadowRenderingState.beginEntityFiltering`.
3. **Gates every FBO/program mixin on `ShadowRenderingState`** so the main-pass machinery does not fire and rebind the main FBO during the shadow pass.

Consequence in our port: entities either write no depth (no program / wrong program) or get drawn to the **main framebuffer** (the "2 windows" artifact) because the main-pass entity/terrain mixins are not shadow-gated and rebind the main FBO. The shadow FBO stays cleared (`min=1.0`), which is exactly what the `[SHADOWDEPTH]` probe reported.

---

## 1. Vanilla 1.12.2 render flow (per frame)

Source: `EntityRenderer` + `RenderGlobal` (MCP decompile).

`EntityRenderer.renderWorld(float, long)` (1285) → `renderWorldPass(int pass, float, long)` (1318). Order inside a pass:

1. `setupCameraTransform(partialTicks, pass)` — 1329. Loads camera modelview + projection onto the GL stack.
2. `renderglobal.renderSky(partialTicks, pass)` — 1349 (only if `renderDistanceChunks >= 4`). Extends far plane to `far*2.0`.
3. `renderglobal.setupTerrain(entity, partialTicks, camera, frameCount, playerSpectator)` — 1369. Builds chunk render lists (Sodium/Relictium backend). **No FBO bind here.**
4. `renderglobal.renderBlockLayer(SOLID/CUTOUT_MIPPED/CUTOUT, ...)` — 1381–1387.
5. `renderglobal.renderEntities(entity, icamera, partialTicks)` — 1400 (pass 0). **This is where block/tile entities are drawn too** (the `"blockentities"` section, 712–738). **No FBO bind here.**
6. `drawSelectionBox` — 1415; `drawBlockDamageTexture` — 1428.
7. `enableLightmap()` 1434 → particles 1436–1440 → `disableLightmap()` 1441.
8. `renderRainSnow` — 1447; `renderglobal.renderWorldBorder` — 1449.
9. `renderglobal.renderBlockLayer(TRANSLUCENT, ...)` — 1460.
10. `renderglobal.renderEntities(...)` — 1466 (pass 1).
11. `ForgeHooksClient.dispatchRenderLast` — 1485.
12. `renderHand(partialTicks, pass)` — 1492 (guarded by `renderHand` flag).

**Framebuffer facts (verified via mc-source):**
- The main world render goes **straight to the default framebuffer (FBO 0 / back buffer)**. `Minecraft.framebuffer` is bound only for entity-outline compositing and screenshots, not for the world pass.
- **No FBO bind exists inside `RenderManager`, `TileEntityRendererDispatcher`, or `Render`.** So vanilla entity/TE rendering cannot itself redirect to another FBO.
- `OpenGlHelper.glBindFramebuffer(int target, int fb)` — 649 (dispatches GL30/ARB/EXT); `GL_FRAMEBUFFER = 36160`.

**Lightmap (verified via mc-source):**
- `OpenGlHelper.lightmapTexUnit = 33985` = **GL_TEXTURE1**.
- `EntityRenderer.updateLightmap(float)` — 882 builds the 256×256 lightmap; `enableLightmap()` — 852 / `disableLightmap()` — 845 bind it to unit 1 with scale `0.00390625` + translate (8,8,8).
- Tessellator lightmap coords: `BufferBuilder.lightmap(int sky, int block)` — 232 → `TEXCOORD_1`. Callers pass packed brightness via `OpenGlHelper.setLightmapTextureCoords(lightmapTexUnit, i%65536, i/65536)`.
- **No `DynamicLights` in vanilla 1.12.2** (mod-added).

**Shadows in vanilla:** only the **blob shadow** — `Render.doRenderShadowAndFire` (330) → `renderShadow` (194) → `renderShadowSingle` (254) draws a flat projected textured quad. **No shadow mapping.**

**Local player:** drawn by `RenderPlayer.doRender` (61); skipped in first person (`entity.isUser() && renderViewEntity == entity`, RenderPlayer 64; and `RenderGlobal.renderEntities` 645 excludes the view entity unless third-person/sleeping). First-person hand: `ItemRenderer.renderItemInFirstPerson` (311) via `renderHand` (790→826).

---

## 2. Modern Iris (reference, `I:\MINECRAFT_MODS\Iris`)

> Note: this tree is **newer than our 1.16.5 baseline**. Class names differ (`WorldRenderingPipeline` + `IrisRenderingPipeline` instead of `DeferredWorldRenderingPipeline`). Use as architectural intent, not line-for-line.

- `ShadowRenderer.renderShadows(LevelRenderer)` — the shadow pass entry. Binds the shadow FBO once, sets ortho projection + light modelview, renders **terrain then entities** with the shadow gbuffer program.
- Terrain shadow rendering is driven through the chunk backend: `MixinShaderChunkRenderer` (49) switches the active program to the shadow variant when `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` is true.
- Entities: rendered through the normal entity render path; `ShadowRenderingState` selects the shadow entity program and the shadow FBO is already bound.
- `ShadowRenderingState` is the single global flag gating terrain + entity + program selection.

---

## 3. The working fork (`net.oculus`, `I:\MINECRAFT_MODS\Oculus\oculus-1.12.2`)

This is the reference we should mirror. It is a direct Iris 1.16.5 port (`ShadowRenderer.java:75` — "Port from Iris 1.16.5 ShadowRenderer").

### 3.1 Hook — `LevelRendererMixin` (mixes `EntityRenderer`)
`@Redirect` on `renderWorldPass` → `RenderGlobal.setupTerrain(Entity, double, ICamera, int, boolean)` (lines 92–120):

```java
private void oculus$setupTerrain(RenderGlobal rg, Entity e, double pt, ICamera cam, int fc, boolean spec) {
    WorldRenderingPipeline pipeline = PipelineManager.INSTANCE.getPipelineNullable();
    if (!oculus$shadowTerrainRenderedThisFrame && pipeline != null) {
        oculus$shadowTerrainRenderedThisFrame = true;          // guard: run once per frame
        pipeline.renderShadows(rg, e, (float) pt);              // shadow pass FIRST
    }
    // ... then the real setupTerrain for the main pass
    rg.setupTerrain(e, pt, effectiveCamera, fc, spec);
}
```

Key: the shadow pass runs **before** the main `setupTerrain`, and a per-frame boolean prevents recursion when the shadow pass itself calls `setupTerrain`.

### 3.2 Pipeline — `ShaderWorldRenderingPipeline.renderShadows` (853)
Calls `ensureShadowRendererInitialized()` then `shadowRenderer.renderShadows(renderGlobal, cameraEntity, partialTicks)`.

### 3.3 Shadow pass — `ShadowRenderer.renderShadows` (354) — THE HEART

Sequence (verified, line numbers from fork source):

1. `ShadowRenderingState.beginShadowPass(shadowProjection)` — **line 404**. Sets the global flag + stores the shadow projection. **This is what gates every downstream mixin.**
2. `shadowFramebuffer.bind()` — 405; `glViewport(0,0,res,res)` — 406.
3. Depth: `enableDepth`, `depthFunc(LEQUAL)`, `depthMask(true)`, `disableCull`, `colorMask(true×4)`, `shadeModel(FLAT)` — 409–414.
4. Push **PROJECTION**, load `shadowProjection` — 416–420. Push **MODELVIEW**, load `shadowModelView` — 422–425.
5. `renderGlobal.setDisplayListEntitiesDirty()` — 432.
6. **Shadow terrain:** `renderGlobal.setupTerrain(cameraEntity, partialTicks, shadowCamera, shadowFrameCounter++, false)` — **433**. This re-enters `oculus$setupTerrain`, but the guard is already set so it does NOT recurse into `renderShadows`; it builds chunk lists with the shadow camera. The Relictium/Sodium backend renders chunks with the **shadow program** (gated by `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` in `RelictiumChunkRenderManagerMixin` / `RelictiumSodiumWorldRendererShadowMixin`).
7. Bind block atlas, disable item lighting — 439–441.
8. **Shadow terrain layers:** `renderShadowBlockLayer(SOLID/CUTOUT/CUTOUT_MIPPED)` — 446–452.
9. **Entities / player / block entities** (457–515):
   - `ShadowRenderingState.beginEntityFiltering(shouldRenderEntities, shouldRenderPlayer, shouldRenderBlockEntities, shadowPlayer)` — 482.
   - `renderGlobal.renderEntities(cameraEntity, entityShadowCamera, partialTicks)` — **487**. This is the **full vanilla entity loop** (includes TEs). `RenderManagerMixin` cancels any entity that fails `ShadowRenderingState.shouldRenderEntity(entity)` (HEAD inject, cancellable, on `renderEntityStatic`/`renderMultipass`/`renderEntity`).
   - For the player specifically: `renderShadowPlayerEntity` (599) calls `GbufferPrograms.beginEntities()` (638) + `enableLightmap()` + renders player/passengers/vehicle via `renderShadowEntityIfRenderable` → `renderManager.renderEntityStatic` (671–674).
10. `shadowMap.copyDepthToNoTranslucents()` — 517.
11. Translucent terrain — 520–536.
12. Composite computes, mipmaps, depth validation — 538–545.
13. **Restore:** `restoreAfterShadowRender` → `restoreShadowBindings` → `ShadowRenderingState.endShadowPass()` (939) + restore FBO/viewport/texture/GL state.

### 3.4 The gating mixins (the architecture our port lacks)

- **`RenderManagerMixin`** (mixes `RenderManager`): HEAD-inject (cancellable) on `renderEntityStatic`/`renderMultipass`/`renderEntity` → `if (!ShadowRenderingState.shouldRenderEntity(entity)) ci.cancel();`. Also suppresses the vanilla blob shadow (`oculus$maybeSuppressVanillaEntityShadow`) and captures the current entity id. **This is how the fork renders only the right entities into the shadow FBO without a raw loop.**
- **`TileEntityRendererDispatcherMixin`**: `if (!ShadowRenderingState.shouldRenderBlockEntities())` cancel.
- **`RelictiumChunkRenderManagerMixin` / `RelictiumSodiumWorldRendererShadowMixin`**: check `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` to render terrain with the shadow program into the shadow FBO.
- **`ShadowRenderingState`**: `beginShadowPass(proj)` / `endShadowPass()` / `beginEntityFiltering(...)` / `shouldRenderEntity(entity)` / `shouldRenderBlockEntities()` / `isActive()` / `areShadowsCurrentlyBeingRendered()`.

### 3.5 What the fork does NOT do
- It does **not** call `rm.setRenderPosition(0,0,0)` for the shadow pass. The vanilla `renderEntities` loop sets the render position itself (via `staticPlayerX/Y/Z` and the RenderManager). The player is rendered with `renderManager.setRenderPosition(interpolated renderViewEntity position)` (629–632) — i.e. **camera-relative**, not origin.
- It does **not** render entities in a hand-rolled `for` loop; it uses the engine's `renderEntities`.

---

## 4. Our port (`net.coderbot.iris`, `I:\MINECRAFT_MODS\Oculus-1.12_`)

### 4.1 Hook — `MixinLevelRenderer.iris$renderTerrainShadows` (103–130)
`@Inject` at the `setupTerrain` INVOKE inside `renderWorldPass`. Calls `pipeline.renderShadows(null)` (line 129). **Passes `null`** (no `RenderGlobal`, no camera entity) — so our `renderShadows` cannot call `renderGlobal.setupTerrain` for shadow terrain (Phase B unimplemented).

### 4.2 `ShadowRenderer.renderShadows(ActiveRenderInfo)` (399–534) — current state

- Saves `prevFb` (429), viewport (431).
- `targets.clearDepthToLit()` (434), `targets.getDepthSourceFb().bind()` (435), `glViewport(0,0,res,res)` (436).
- `[SHADOWBIND]` probe (441–443): prints `depthSourceFb.id` / `boundFb` / `prevFb`.
- `ACTIVE = true` (446); publishes `PROJECTION`/`MODELVIEW` statics (447–448).
- `setupGlState(shadowProj)` (451): projection push + load ortho, `disableCull`.
- MODELVIEW push + `glLoadMatrix(shadowModelView)` (454–460). **Direct buffer (LWJGL2 fix).**
- `rm.setRenderShadow(false)` (466), **`rm.setRenderPosition(0,0,0)`** (467).
- **Entities:** raw `for (Entity e : world.loadedEntityList) rm.renderEntityStatic(e, tickDelta, false)` (470–482). **No shadow gbuffer program is bound first.**
- `rm.setRenderShadow(prevRenderShadow)` (483).
- **Block entities:** raw `for (TileEntity te : world.loadedTileEntityList) ted.render(te, x, y, z, tickDelta, -1, 1.0F)` (489–500).
- `rm.setRenderPosition(camPos)` restore (507–508). **(Fix deployed in `bak-20260829-2200`.)**
- `[SHADOWDEPTH]` probe (512–521): re-binds shadow FBO, `glReadPixels` center 2×2 depth. Reported `min=1.0` (empty) — entities wrote no depth.
- Restore MODELVIEW pop, `restoreGlState()`, `ACTIVE=false`, viewport + `OpenGlHelper.glBindFramebuffer(FRAMEBUFFER, prevFb)` (524–531).

### 4.3 What our port HAS vs. the fork

| Piece | Fork | Our port |
|---|---|---|
| `ShadowRenderingState` class | full (begin/end/entity-filter) | minimal: `areShadowsCurrentlyBeingRendered()` → `ShadowRenderer.ACTIVE`; `getShadowOrthoMatrix()` |
| `beginShadowPass` call in `renderShadows` | **yes (404)** | **NO** (only `ACTIVE=true`) |
| `RenderManagerMixin` (entity gate) | **yes** | **NO** |
| `TileEntityRendererDispatcherMixin` (TE gate) | **yes** | **NO** |
| Shadow gbuffer program bound for entities | **yes** (`GbufferPrograms.beginEntities()`) | **NO** |
| Entities via `renderGlobal.renderEntities` | **yes** | **NO** (raw loop) |
| Terrain shadows (Phase B) | **yes** (`setupTerrain` + Sodium shadow-gated) | **NO** (unimplemented) |
| `MixinGlStateManager_FramebufferBinding` | n/a (different impl) | present — only de-dups redundant binds, does **not** redirect to main FBO |

### 4.4 Why entities land on screen (the "2 windows")

Two compounding defects, both rooted in the missing shadow-program + missing vanilla-loop + missing mixin gating:

1. **No shadow program bound.** When `rm.renderEntityStatic` runs, the Iris entity-program machinery (if it fires) binds the **main-pass** gbuffer entity program, which is set up to write into the main gbuffer FBO's attachments and sample the main lightmap. With the shadow FBO bound, color may go to `shadowcolor0` but depth handling / program intent is wrong; or the program is not the shadow variant and writes nothing useful to depth. Result: shadow FBO depth stays cleared (`min=1.0`).
2. **Main-pass mixins not shadow-gated.** Our `DeferredWorldRenderingPipeline` binds the main gbuffer FBO during the world pass. If any mixin on the entity/terrain path rebinds the main FBO while our `renderShadows` is mid-loop, the entities draw to the **main framebuffer** at the `(0,0,res,res)` viewport — the second "window". The fork prevents this because every such mixin checks `ShadowRenderingState.isActive()` and no-ops during the shadow pass.

The `[SHADOWBIND]` probe (deployed `bak-20260829-2211`) will confirm whether the FBO bind itself holds at entry; but per the user's direction, the fix is architectural, not probe-driven.

---

## 5. Lightmaps across the four

| | Vanilla 1.12.2 | Modern Iris | Fork `net.oculus` | Our port |
|---|---|---|---|---|
| Lightmap unit | GL_TEXTURE1 (33985) | texture unit 1 | GL_TEXTURE1 | GL_TEXTURE1 (atlas=0, lightmap=1) |
| Enable/disable | `EntityRenderer.enable/disableLightmap` | gbuffer program supplies lighting | `mc.entityRenderer.enableLightmap()` inside `renderShadowPlayerEntity` (642) | not called in shadow pass |
| In shadow pass | n/a (no shadow pass) | shadow program uses its own lighting | **enabled for player** (642), disabled for general entities (item lighting off, 441) | **not enabled** |

Note: the fork enables the lightmap **only** for the directly-rendered player (so the player model is lit), and uses `RenderHelper.disableStandardItemLighting()` for the general entity loop. Our port enables neither.

---

## 6. Players & entities — first-person handling

- **Vanilla:** `RenderPlayer.doRender` skips the view entity in first person; `RenderGlobal.renderEntities` excludes it unless third-person/sleeping.
- **Fork:** `shouldRenderFirstPersonPlayerDirectly` (589) checks `thirdPersonView==0 && renderViewEntity==player && !sleeping`. Player rendered via `renderShadowPlayerEntity` with `GbufferPrograms.beginEntities()` + lightmap; general entities via `renderGlobal.renderEntities` (which excludes the view entity in first person automatically).
- **Our port:** raw loop over `loadedEntityList` with `if (!shouldRenderPlayer && entity == player) continue;` (476–478). This excludes the player only if `shouldRenderPlayer` is false — i.e. the player is **never** shadowed in first person, and passengers/vehicle handling is absent. Also no lightmap, no `beginEntities` program.

---

## 7. Recommended fix direction (static, no probe needed)

To make the shadow pass behave like the fork:

1. **Bind the shadow gbuffer program before rendering entities** (mirror `GbufferPrograms.beginEntities()` / the fork's shadow entity program selection). Without this, entities write no depth.
2. **Drive entities through `renderGlobal.renderEntities(cameraEntity, shadowCamera, partialTicks)`** instead of the raw `loadedEntityList` loop, and add a `RenderManagerMixin` + `TileEntityRendererDispatcherMixin` gated by `ShadowRenderingState` (mirror the fork). This fixes render-position, player exclusion, and block-entity gating for free.
3. **Gate the main-pass FBO/program mixins on `ShadowRenderingState.isActive()`** so they no-op during the shadow pass (prevents the "2 windows" main-FBO rebind).
4. **Call `ShadowRenderingState.beginShadowPass(shadowProj)` at the start of `renderShadows`** and `endShadowPass()` at the end (our `ShadowRenderingState` already delegates to `ShadowRenderer.ACTIVE`, so this is mostly semantic, but the fork's `beginEntityFiltering`/`shouldRenderEntity` logic must be ported for the mixin gates to work).
5. **Phase B (terrain shadows):** call `renderGlobal.setupTerrain(cameraEntity, partialTicks, shadowCamera, ...)` from `renderShadows` (requires passing `RenderGlobal` from the mixin, i.e. `pipeline.renderShadows(renderGlobal, entity, partialTicks)` like the fork) and let the Sodium backend's `ShadowRenderingState` gate render terrain into the shadow FBO.

---

## 8. Open questions / unverified

- `[SHADOWBIND]` probe result (deployed `bak-20260829-2211`) not yet pasted by user — would confirm whether the FBO bind holds at entry. **Unverified** whether the bind is lost mid-loop vs. entities simply writing no depth.
- Whether our port's entity-program mixin fires during `rm.renderEntityStatic` and which program it binds. **Unverified** — needs a read of our `GbufferPrograms` / entity render mixin.
- Player shadow in first person: currently disabled in our port; fork renders the player directly. **Unverified** what Complementary expects.
- Reload player-vanish bug (F5 player body vanishes after reload) — separate, **unverified**.

---

## 9. File map

| Role | Fork (`net.oculus`) | Our port (`net.coderbot.iris`) |
|---|---|---|
| Hook | `mixin/pipeline/LevelRendererMixin.java` (`@Redirect setupTerrain`) | `mixin/MixinLevelRenderer.java` (`iris$renderTerrainShadows` `@Inject`) |
| Pipeline | `pipeline/ShaderWorldRenderingPipeline.java` (`renderShadows` 853) | `pipeline/DeferredWorldRenderingPipeline.java` (`renderShadows` ~1156) |
| Shadow pass | `pipeline/shadow/ShadowRenderer.java` (354) | `pipeline/ShadowRenderer.java` (399) |
| Shadow state | `pipeline/shadow/ShadowRenderingState.java` | `shadows/ShadowRenderingState.java` |
| Entity gate | `mixin/pipeline/RenderManagerMixin.java` | **absent** |
| TE gate | `mixin/pipeline/TileEntityRendererDispatcherMixin.java` | **absent** |
| Terrain shadow | `mixin/pipeline/RelictiumChunkRenderManagerMixin.java`, `RelictiumSodiumWorldRendererShadowMixin.java` | `compat/sodium/mixin/shadow_map/MixinChunkRenderManager.java` etc. (present, gated on `ShadowRenderingState`) |
| FBO bind tracking | `gl/OculusRenderSystem.restoreFramebufferBindings` | `mixin/MixinGlStateManager_FramebufferBinding.java` |
