# Oculus 1.12.2 — How terrain rendering actually works (step by step)

This document describes the real, verified rendering flow of the Oculus 1.12.2 port
(`I:\MINECRAFT_MODS\Oculus-1.12_`) running against **Relictium's bundled Sodium**
(`I:\MINECRAFT_MODS\Relictium\src\main\java\me\jellysquid\mods\sodium\...`), which is
**not** upstream Sodium: it carries a custom `IShaderPipeline` extension point that
upstream Sodium does not have.

Everything below was read from source. Where something is inferred rather than
verified, it is marked `[inferred]`.

---

## 0. TL;DR

- Relictium's Sodium has a `ShaderPipelineManager` + `IShaderPipeline` hook.
  When a shader pack is active, Oculus registers `DeferredWorldRenderingPipeline`
  as the active pipeline, and Sodium's chunk backend **delegates** `createShaders`,
  `begin`, `end`, `delete`, `getVertexType` to it.
- There are **two different shader programs** that could draw Sodium's chunks:
  1. the pipeline's **gbuffer programs** (patched with the `ATTRIBUTES` patch —
     they use fixed-function built-ins `gl_Vertex`, `gl_Color`, `gl_Normal`,
     `gl_MultiTexCoord0/1/2`), and
  2. the **Sodium override programs** (`IrisChunkProgram`, patched with the
     `SODIUM_TERRAIN` patch — they use `iris_Pos`, `iris_Color`, ... and the
     `iris_ModelViewMatrix` family of uniforms).
- The chunk vertex data (XHFP format) is laid out for **family 2** (locations
  0–9). Family 1 expects the fixed-function built-in locations (0, 2, 3, 8, 9, 10).
- **The bug:** on the active-pipeline path the override program is created but
  **never bound**. The pipeline's `Pass.use()` binds the gbuffer program instead.
  Only `gl_Vertex` (location 0) happens to line up, so positions/depth are correct
  but colour, texture coords, lightmap and normals all read the wrong attribute
  slots → **black terrain with valid depth → "sky visible, world black"**.
- The fix is two lines: bind + `setup()` the override program in
  `iris$beginSodiumTerrain`, and stop `Pass.use()` from overwriting it.

---

## 1. The cast of pieces

| Piece | File | Role |
|---|---|---|
| `IShaderPipeline` | `Relictium\...\gl\shader\IShaderPipeline.java` | Sodium-side extension point: `createShaders`, `begin(pass)`, `end(pass)`, `delete`, `getVertexType`, `isReady` |
| `ShaderPipelineManager` | `Relictium\...\gl\shader\ShaderPipelineManager.java` | static holder of the active pipeline |
| `ChunkRenderShaderBackend` | `Relictium\...\render\chunk\shader\ChunkRenderShaderBackend.java` | base class of the multidraw backend; delegates to the pipeline when one is active |
| `MultidrawChunkRenderBackend` | `Relictium\...\backends\multidraw\MultidrawChunkRenderBackend.java` | the actual chunk renderer (indirect multidraw) |
| `ChunkRenderManager.renderLayer` | `Relictium\...\render\chunk\ChunkRenderManager.java` (line 451) | per-pass entry point: `begin(pass)` → `render(...)` → `end()` |
| `DeferredWorldRenderingPipeline` | `Oculus\...\pipeline\DeferredWorldRenderingPipeline.java` | the pipeline; implements `WorldRenderingPipeline`, `RenderTargetStateListener` **and `IShaderPipeline`** |
| `PipelineManager` | `Oculus\...\pipeline\PipelineManager.java` | calls `ShaderPipelineManager.setActivePipeline((IShaderPipeline) pipeline)` (lines 55–57 / 75–77) |
| `IrisChunkProgramOverrides` | `Oculus\...\compat\sodium\impl\shader_overrides\IrisChunkProgramOverrides.java` | compiles the SODIUM_TERRAIN-patched override programs |
| `IrisChunkProgram` | `Oculus\...\compat\sodium\impl\shader_overrides\IrisChunkProgram.java` | the override program class; `setup()` feeds `iris_ModelViewMatrix`/`iris_NormalMatrix` from the GL matrix stack |
| `MixinChunkRenderShaderBackend` | `Oculus\...\compat\sodium\mixin\shader_overrides\MixinChunkRenderShaderBackend.java` | the hook that runs `iris$beginSodiumTerrain` |
| `MixinChunkRenderManager` | `Oculus\...\compat\sodium\mixin\shader_overrides\MixinChunkRenderManager.java` | redirect on the **no-arg** `begin()` — has no candidates on this fork |
| `IrisChunkShaderBindingPoints` | `Oculus\...\compat\sodium\impl\IrisChunkShaderBindingPoints.java` | NORMAL=5, TANGENT=6, MID_TEX_COORD=7, BLOCK_ID=8, MID_BLOCK=9 |
| `MixinChunkOneshotGraphicsState` / `MixinMultidrawChunkRenderBackend` | `Oculus\...\compat\sodium\mixin\vertex_format\` | add the Iris bindings to the chunk VAO |
| `AttributeTransformer` | `Oculus\...\pipeline\transform\AttributeTransformer.java` | the `ATTRIBUTES` patch (gbuffer programs) |
| `SodiumTerrainTransformer` | `Oculus\...\pipeline\transform\SodiumTerrainTransformer.java` | the `SODIUM_TERRAIN` patch (override programs) |
| `SodiumTerrainPipeline` | `Oculus\...\pipeline\SodiumTerrainPipeline.java` | produces the patched override shader sources + uniforms |

---

## 2. The two shader families

### 2.1 ATTRIBUTES-patched gbuffer programs (the pipeline's `ProgramTable`)

Built in `DeferredWorldRenderingPipeline.createPass` via
`TransformPatcher.patchAttributes(...)` → `AttributeTransformer`.

What the patch does (verified, `AttributeTransformer.java`):

- keeps `gl_Vertex`, `gl_Color`, `gl_Normal`, `gl_MultiTexCoord0/1/2` — the
  **fixed-function built-ins**;
- renames `gl_TextureMatrix` → `iris_TextureMatrix` and injects
  `iris_TextureMatrix[8]`, `iris_LightmapTextureMatrix`, `iris_ONE_OVER_256/32`;
- when lightmap is available: renames `gl_MultiTexCoord1` → `gl_MultiTexCoord2`;
- when `gl_MultiTexCoord3` is present: renames it to `mc_midTexCoord` and
  declares `attribute vec4 mc_midTexCoord;`.

The patched dump `025_gbuffers_terrain.vsh` shows the result:
`position = gbufferModelViewInverse * gl_ModelViewMatrix * gl_Vertex;` and
`gl_Position = gl_ProjectionMatrix * gbufferModelView * position;`.

Attribute bindings applied by the pipeline (`createPassInner`, lines 717–720):
```
mc_Entity     → 11
mc_midTexCoord → 12
at_tangent    → 13
at_midBlock   → 14
```
Everything else is read through the fixed-function built-ins, whose locations
are fixed by GLSL 130 compatibility:
```
gl_Vertex          → 0
gl_Normal          → 2
gl_Color           → 3
gl_MultiTexCoord0  → 8
gl_MultiTexCoord1  → 9
gl_MultiTexCoord2  → 10
```

### 2.2 `SODIUM_TERRAIN`-patched override programs (`IrisChunkProgramOverrides`)

Sources come from `SodiumTerrainPipeline` (terrain = first of
`gbuffers_terrain`/`gbuffers_textured_lit`/`gbuffers_textured`/`gbuffers_basic`,
translucent = `gbuffers_water`, shadow = `shadow`), patched with
`TransformPatcher.patchSodiumTerrain(...)` (`SodiumTerrainTransformer`).

The patch (verified, `SodiumTerrainTransformer.java`):
- injects attributes `iris_Pos`, `iris_Color`, `iris_TexCoord`, `iris_LightCoord`,
  `iris_Normal`, `iris_ModelOffset` and uniforms `u_ModelScale`, `u_TextureScale`;
- rewrites `gl_Vertex` → `vec4((iris_Pos * u_ModelScale) + iris_ModelOffset.xyz, 1.0)`,
  `gl_MultiTexCoord0` → `vec4(iris_TexCoord * u_TextureScale, 0.0, 1.0)`,
  `gl_MultiTexCoord1/2` → `iris_LightTexCoord`, `gl_Color` → `iris_Color`,
  `gl_Normal` → `iris_Normal`;
- injects uniforms `iris_ModelViewMatrix`, `u_ModelViewProjectionMatrix`,
  `iris_NormalMatrix`, `iris_LightmapTextureMatrix` and renames
  `gl_ModelViewMatrix` → `iris_ModelViewMatrix`,
  `gl_ModelViewProjectionMatrix` → `u_ModelViewProjectionMatrix`,
  `gl_NormalMatrix` → `mat3(iris_NormalMatrix)`,
  `gl_TextureMatrix[0]` → `mat4(1.0)`, `gl_TextureMatrix[1]` → `iris_LightmapTextureMatrix`.

The patched dump (`105_gbuffers_terrain_sodium.vsh`) shows:
```glsl
uniform mat4 iris_ModelViewMatrix;
uniform mat4 u_ModelViewProjectionMatrix;
uniform mat4 iris_NormalMatrix;
...
vec4 position = gbufferModelViewInverse * iris_ModelViewMatrix
              * vec4((iris_Pos * u_ModelScale) + iris_ModelOffset.xyz, 1.0f);
gl_Position = gl_ProjectionMatrix * gbufferModelView * position;
```

Attribute bindings (`IrisChunkProgramOverrides.createShader`, lines 135–144):
```
iris_Pos        → 0   (ChunkShaderBindingPoints.POSITION)
iris_Color      → 1   (COLOR)
iris_TexCoord   → 2   (TEX_COORD)
iris_LightCoord → 3   (LIGHT_COORD)
iris_ModelOffset→ 4   (MODEL_OFFSET)
iris_Normal     → 5   (IrisChunkShaderBindingPoints.NORMAL)
at_tangent      → 6   (TANGENT)
mc_midTexCoord  → 7   (MID_TEX_COORD)
mc_Entity       → 8   (BLOCK_ID)
at_midBlock     → 9   (MID_BLOCK)
```

Uniforms come from `SodiumTerrainPipeline.initUniforms` =
`CommonUniforms` + `BuiltinReplacementUniforms` (which supplies
`iris_LightmapTextureMatrix` at `ONCE` frequency).

---

## 3. The two vertex layouts

### 3.1 The XHFP chunk VAO (what Sodium actually uploads)

`getVertexType()` returns `IrisModelVertexFormats.MODEL_VERTEX_XHFP` (stride 44).
The VAO is built by Sodium's `createRegionTessellation` (base bindings) plus the
Iris mixins (`MixinMultidrawChunkRenderBackend` / `MixinChunkOneshotGraphicsState`)
which append the extended bindings:

```
location 0  POSITION      (Sodium base)
location 1  COLOR         (Sodium base)
location 2  TEX_COORD     (Sodium base)
location 3  LIGHT_COORD   (Sodium base)
location 4  MODEL_OFFSET  (Sodium base, instanced from the uniform buffer)
location 5  NORMAL        (Iris)
location 6  TANGENT       (Iris)
location 7  MID_TEX_COORD (Iris)
location 8  BLOCK_ID      (Iris)
location 9  MID_BLOCK     (Iris)
```

### 3.2 The fixed-function built-in locations (what the gbuffer programs expect)

```
gl_Vertex          → 0   ✓ matches POSITION
gl_Normal          → 2   ✗ reads TEX_COORD
gl_Color           → 3   ✗ reads LIGHT_COORD
gl_MultiTexCoord0  → 8   ✗ reads BLOCK_ID
gl_MultiTexCoord1  → 9   ✗ reads MID_BLOCK
gl_MultiTexCoord2  → 10  ✗ unbound → (0,0,0,1)
mc_Entity          → 11  ✗ unbound (XHFP has BLOCK_ID at 8)
mc_midTexCoord     → 12  ✗ unbound (XHFP has MID_TEX_COORD at 7)
at_tangent         → 13  ✗ unbound (XHFP has TANGENT at 6)
at_midBlock        → 14  ✗ unbound (XHFP has MID_BLOCK at 9)
```

**Only `gl_Vertex`/location 0 lines up.** That single fact explains the whole
symptom: positions (and therefore depth) are correct, everything else is garbage.

---

## 4. The per-frame flow, step by step

### 4.1 Frame start — matrices captured

`MixinLevelRenderer.iris$beginLevelRender` captures the fixed-function
modelview/projection into `CapturedRenderingState`
(`setGbufferModelView(Matrix4f.fromFloatBuffer(MODELVIEW_BUFFER))`, line 85).
These feed `gbufferModelView` / `gbufferProjection` used by the shaders.

### 4.2 Phase tracking

The render mixins call `pipeline.setPhase(...)` for each stage
(SKY, TERRAIN_SOLID, TERRAIN_CUTOUT_MIPPED, TERRAIN_CUTOUT, ENTITIES, ...).
`setPhase` → `GbufferPrograms.runPhaseChangeNotifier()` → `syncProgram()` →
`matchPass()` → `beginPass(pass)` → `Pass.use()` binds the right FBO + gbuffer
program for that stage.

### 4.3 Terrain — `ChunkRenderManager.renderLayer(pass, x, y, z)`

```
((ChunkRenderShaderBackend<?>) backend).begin(pass);   // 1-arg form
backend.render(commandList, iterator, camera);
backend.end();
```

Note: `MixinChunkRenderManager` redirects the **no-arg** `begin()` — but
Relictium's `renderLayer` calls the **1-arg** `begin(pass)`, so that redirect has
no candidates (`require = 0`, silent no-op). The `ChunkRenderBackendExt.iris$begin`
interface method is therefore **dead code on this fork**.

### 4.4 `begin(pass)` — the mixin hook fires

`MixinChunkRenderShaderBackend.iris$onBegin` is `@Inject` at HEAD of
`begin(BlockRenderPass)` and calls `iris$beginSodiumTerrain(pass)`:

1. if `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` → `disableCull()`;
2. `override = irisChunkProgramOverrides.getProgramOverride(device, pass)` —
   the SODIUM_TERRAIN-patched `IrisChunkProgram` for
   GBUFFER_SOLID / GBUFFER_TRANSLUCENT / SHADOW;
3. `pipeline.beginSodiumTerrainRendering()`:
   - `sodiumTerrainRendering = true`
   - `syncProgram()` → `matchPass()` → since `sodiumTerrainRendering`,
     `beginPass(table.match(TERRAIN_OPAQUE, {texture=true, lightmap=true, overlay=false}))`
   - `Pass.use()`:
     - binds `framebufferBeforeTranslucents` (or `framebufferAfterTranslucents`)
     - sets the viewport
     - **binds the gbuffer program** (`program.use()`) — see §5, this is the bug
     - applies alpha-test / blend overrides

Then the original `begin(pass)` body runs. With a pipeline active it
early-returns:

```java
public void begin(BlockRenderPass pass) {
    IShaderPipeline pipeline = ShaderPipelineManager.getActivePipeline();
    if (pipeline != null) {
        this.activePass = pass;
        pipeline.begin(pass);   // → matchPass() again → no-op (current == pass)
        return;                 // ← activeProgram is NEVER assigned
    }
    // ...Sodium's own path (activeProgram = ..., bind(), setup()) — NOT reached
}
```

### 4.5 The multidraw — `MultidrawChunkRenderBackend.render(...)`

Builds the indirect command buffer, uploads the per-chunk offset uniform buffer,
binds `GL_DRAW_INDIRECT_BUFFER`, then issues `multiDrawArraysIndirect` per region.
**It never binds a program itself** — it draws with whatever program is currently
bound (i.e. whatever `begin(pass)` left active).

### 4.6 `end()` — teardown

```java
public void end() {
    IShaderPipeline pipeline = ShaderPipelineManager.getActivePipeline();
    if (pipeline != null) {
        pipeline.end(this.activePass);   // current.stopUsing(); current = null; Program.unbind();
        this.activePass = null;
        return;
    }
    ...
}
```

Then the mixin `iris$onEnd` fires at RETURN of `end()`:
`ProgramUniforms.clearActiveUniforms(); ProgramSamplers.clearActiveSamplers();`
and `endSodiumTerrainRendering()` → `sodiumTerrainRendering = false; current = null;
syncProgram()` → `matchPass()` → `beginPass(...)` → binds the gbuffer program for
the next stage (entities etc.).

### 4.7 What the next stage sees

After terrain, the gbuffer program for the current phase is bound again by
`beginPass`, so entities / block entities / hand render with the correct pass.

---

## 5. Where it breaks (the bug)

On the active-pipeline path:

1. The override program (the only one whose attributes match the XHFP VAO) is
   **compiled but never bound**:
   - Relictium's `begin(pass)` early-returns after `pipeline.begin(pass)` and
     never assigns `activeProgram`;
   - the upstream swap mechanism (`iris$applyOverride`, an `@Inject` on the
     PUTFIELD of `activeProgram` in the **no-arg** `begin()`) never fires because
     the no-arg `begin()` is never called on this fork.
2. `Pass.use()` binds the **gbuffer program** instead (the port's "Always bind"
   comment at lines 1365–1368 explicitly says it does this because otherwise
   "NO program bound for the multidraw").
3. The gbuffer program expects fixed-function attribute locations
   (0, 2, 3, 8, 9, 10, 11–14) but the XHFP VAO provides data at 0–9.
   Only `gl_Vertex` (0) matches.
4. Result: vertices and depth are correct; colour, texture coords, lightmap and
   normals read the wrong slots → **black terrain with valid depth** → the
   composite stage draws sky where depth is empty and black where terrain is.

Secondary issue (moot on the current path, relevant once the override is bound):
`iris_ModelViewMatrix`, `u_ModelViewProjectionMatrix` and `iris_NormalMatrix` are
registered as **externally managed** (`ExternallyManagedUniforms`) — the uniform
system deliberately skips them. The only code that sets them is
`IrisChunkProgram.setup()`, which reads the GL matrix stack via
`glGetFloat(GL_MODELVIEW_MATRIX)`. So the override program must be bound **and**
`setup()` must be called on it.

---

## 6. Evidence (from the launcher log + shader dumps)

- `[SYNC DEBUG #0..19]` — `sodiumTerrain=true` during terrain phases with
  `current=Pass@...` (a real terrain pass is selected); `sodiumTerrain=false`
  → `current=null`. The state machine works; the wrong program is bound.
- `[READBACK]` — `colortex0` centre = `0,0,0,0` after deferred, after composite,
  and final; `glErr=1282/1286` only on the `-MAIN` readbacks, `-ALT` reads clean.
  The gbuffer genuinely contains no terrain colour.
- Patched shader dumps in `G:\Minecraft\game\home\Forge 1.12.2\patched_shaders`:
  - `025_gbuffers_terrain` — ATTRIBUTES patch, uses `gl_Vertex`/`gl_ModelViewMatrix`.
  - `105_gbuffers_terrain_sodium` — SODIUM_TERRAIN patch, uses
    `iris_Pos`/`iris_ModelViewMatrix`/`u_ModelViewProjectionMatrix`.
- Log warnings `No uniform exists with name: iris_ModelViewMatrix in program
  sodium:chunk_shader_for_shadow` — the shadow override program does not declare
  the iris matrix uniforms (see §8).

---

## 7. The fix (applied)

### 7.1 Render-logic parity with upstream Sodium (Relictium side)

Relictium's `ChunkRenderShaderBackend.begin(pass)` now binds and sets up the
active program even when a custom pipeline is active — mirroring upstream
Sodium, whose `begin()` always binds `activeProgram`:

```java
if (pipeline != null) {
    this.activePass = pass;
    pipeline.begin(pass);
    if (this.activeProgram != null) {
        this.activeProgram.bind();
        this.activeProgram.setup(this.vertexType.getModelScale(), this.vertexType.getTextureScale());
    }
    return;
}
```

### 7.2 The mixin swaps `activeProgram` (upstream `iris$applyOverride` pattern)

`MixinChunkRenderShaderBackend.iris$beginSodiumTerrain` now swaps
`activeProgram` to the override program instead of binding it directly; the
backend's `begin(pass)` performs the bind (7.1):

```java
this.override = irisChunkProgramOverrides.getProgramOverride(device, pass);
this.activeProgram = this.override;   // null-safe: clears stale program when no override
Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::beginSodiumTerrainRendering);
```

`IrisChunkProgram.setup()` then:
- calls `super.setup(...)` (u_BlockTex/u_LightTex/u_ModelScale/u_TextureScale/
  u_ModelViewProjectionMatrix from `GameRendererContext`),
- updates the Iris uniforms/samplers/images (incl. `iris_LightmapTextureMatrix`),
- reads the GL modelview and sets `iris_ModelViewMatrix` + `iris_NormalMatrix`.

### 7.3 `Pass.use()` no longer overwrites it

`DeferredWorldRenderingPipeline.Pass.use()` (lines 1365–1371): skip the gbuffer
program when the sodium override is in charge:

```java
if (!sodiumTerrainRendering && program != null) {
    program.use();
}
```

(Strictly optional now that the bind happens after `pipeline.begin(pass)`, but
it avoids binding and re-uniforming the gbuffer program that the override would
immediately replace.)

### 7.4 Dead code removed

- `MixinChunkRenderManager` (the `require = 0` redirect on the no-arg `begin()`
  that had **zero candidates** on this fork) — deleted, and removed from
  `mixins.oculus.compat.sodium.json`.
- `ChunkRenderBackendExt` interface + `iris$begin` — deleted (only used by the
  dead redirect).
- The direct `override.bind()`/`setup()` in the mixin — deleted in favour of the
  swap + backend bind (7.1/7.2).
- All remaining `require = 0` in `MixinChunkRenderShaderBackend` raised to
  `require = 1` — every hook's target exists in the pinned Relictium jar, so a
  future fork mismatch now crashes loudly at startup instead of silently
  producing a black screen.

Order of operations after the fix (per pass):
1. `iris$beginSodiumTerrain` (HEAD of `begin(pass)`) → swaps `activeProgram` to
   the override, calls `beginSodiumTerrainRendering()` (sets flag + `Pass.use()`);
2. `pipeline.begin(pass)` → `matchPass()` → `Pass.use()` → binds FBO + viewport,
   **skips** `program.use()`;
3. Relictium's `begin(pass)` binds `activeProgram` (the override) + `setup()`;
4. multidraw renders with the override program → correct attributes → correct
   colour/lightmap/normals;
5. `end()` → `pipeline.end(pass)` (`Program.unbind()`) → `iris$onEnd` →
   `endSodiumTerrainRendering()` → next stage binds its gbuffer program as usual.

Edge case: a pack without a terrain shader yields `override == null`; the swap
clears `activeProgram`, the backend skips the bind, and nothing is bound (black
terrain). Acceptable — such a pack cannot render terrain anyway.

---

## 8. Shadow pass notes

- During shadow rendering `iris$beginSodiumTerrain` disables culling and
  `getProgramOverride` returns the SHADOW override program.
- The log warning `No uniform exists with name: iris_ModelViewMatrix in program
  sodium:chunk_shader_for_shadow` shows the shadow override program does **not**
  declare the iris matrix uniforms (the patch or the pack's shadow shader differs).
  `IrisChunkProgram.setup()` guards `location == -1` and skips them, so this is
  not fatal — but the shadow path was not fully traced in this session.
  `[inferred]`

---

## 9. Open questions

- Does the shadow override program actually get the `SODIUM_TERRAIN` patch, or
  does the pack's `shadow.vsh` simply not use the renamed matrices?
- `u_ModelViewProjectionMatrix` is declared by the patch but the terrain vertex
  shader computes `gl_Position` from `gl_ProjectionMatrix * gbufferModelView *
  position` — is it used anywhere in the terrain program?
- Relictium's `ChunkProgram` carries extra "shader compatibility" uniforms
  (`u_ModelViewMatrix`, `u_ProjectionMatrix`, `u_ChunkOffset`, `u_CameraPosition`,
  `u_WorldTime`, `u_FrameTimeCounter`) fed from `GameRendererContext` — the
  capture timing of that context was not verified.

---

## 11. Observed render state — v0.02 (user report, 2026-08-11)

**What actually renders on screen** (with the override-program fix + debug build):

1. **Skybox**: renders up to the horizon on Complementary; full skybox on Sildurs.
2. **Entities**: render correctly.
3. **Weather**: renders.
4. **Potion-drop effects**: render in some range; when very close they become plain squares.
5. **Player hand** (Complementary): partly opaque, ~40%.
6. **Blocks**: opaque (they occlude — depth works) but only the wireframe/edges are visible — faces are black.

### 11.1 Reinterpretation of the readbacks (IMPORTANT)

- The center-pixel readbacks (`after-sky colortex0 = 0,0,0,0`, `depthtex0 = 0.0`)
  were **misleading**: the center of the screen is the horizon, where the broken
  terrain would be — nothing draws there, so the probe reads empty even though
  the rest of the screen has content.
- **The gbuffer machinery WORKS**: entities, weather, hand and sky render
  visibly through the same FBO/viewport/color-mask machinery. Suspects 1–3
  (wrong attachment, viewport, color mask) are effectively ruled out.
- **The problem is specific to the terrain draw path**: blocks write depth
  (opaque) but not color (black faces, edges visible). The sodium override
  program is bound (handles 17/20) but its fragment output is black.
- Remaining suspects for the black terrain:
  a) override program's sampler bindings (atlas/lightmap units) wrong;
  b) override program's uniforms (`iris_ModelViewMatrix` family) wrong → black lighting;
  c) attribute data (UV/color) reads zero;
  d) draw buffer during the terrain pass ≠ colortex0.
- The `[TERRAIN FB]` line (attachedTex / viewport / colorMask / drawBuf0 /
  depthFmt) still matters — it confirms the terrain FBO state and the draw
  buffer — but the center-pixel color probes must move to a pixel where the
  terrain actually is (below the horizon, e.g. 75% height).

### 11.2 Minor artifacts (same root cause? unknown yet)

- Hand ~40% opaque on Complementary — alpha/blend issue in the hand pass.
- Potion drops become squares when close — particle texture/UV issue.
- Both are secondary; the terrain is the target.

---

## 10. Session 2026-08-11 — black-screen diagnosis (in progress)

### 10.1 What the 01:12–01:14 log showed (diagnostic build)

- Deferred pipeline active; `[SYNC DEBUG #0..#5]` fired at startup (SKY →
  CUSTOM_SKY, `current=Pass@d53de5f`).
- `[TERRAIN PROG]` fires every frame: override programs swapped in for all four
  passes (SOLID/CUTOUT_MIPPED/CUTOUT/TRANSLUCENT, handles 17/20) — the
  `iris$beginSodiumTerrain` hook works.
- **`[READBACK] after-sky colortex0 MAIN center = 0.0,0.0,0.0,0.0`** — the sky
  pass does NOT write colortex0 (fires every 30 frames at
  `setPhase(TERRAIN_SOLID)`).
- `after-deferred`/`after-composite` MAIN+ALT all `0.0,0.0,0.0,0.0`;
  `after-final main framebuffer` = `0.0,0.0,0.0,0.0` — the whole frame is black
  at center.
- **`[TERRAIN FB]` never printed** — my debug block threw every 30th frame:
  `IllegalArgumentException: Number of remaining buffer elements is 4, must be
  at least 16` at `DeferredWorldRenderingPipeline.endSodiumTerrainRendering`
  (line 1255). **LWJGL 2 quirk: `glGetInteger(GL_VIEWPORT, buf)` requires a
  16-element IntBuffer.** The exception propagated through `backend.end()` →
  `renderLayer`'s catch → `Error rendering chunk layer: SOLID` etc. (logged by
  Relictium). The terrain draw itself still happened; only the debug broke.
- Log integrity: `latest.log` was interleaved by TWO game instances (01:12 and
  11:08 timestamps mixed, garbled lines). Only run one instance when collecting
  diagnostics.

### 10.2 Fixes applied this session (jar rebuilt 01:19, deployed to mods)

1. `IntBuffer.allocate(16)` for the `GL_VIEWPORT` query (was 4 → threw).
2. `after-sky` readback now also reads colortex0 **ALT** (catches the
   flipped-texture case: the gbuffer FBO attaches the flipped set, so the sky
   may live in ALT while MAIN stays empty).
3. New `debugDepthReadback` helper (depth texture attached as depth attachment,
   `GL_DEPTH_COMPONENT` read at center) — answers "does anything write depth at
   all" (fragments vs color-mask issue).

### 10.2b Session 14:41–14:42 (second diagnostic run) + fix 14:59

- `after-sky colortex0 MAIN = 0.0,0.0,0.0,0.0` **and ALT = 0.0,0.0,0.0,0.0** —
  the sky writes NEITHER texture of the flipped set.
- `after-sky depthtex0 center = 0.0` — depth also empty (or readback format
  ambiguous; `depthFmt` will disambiguate once `[TERRAIN FB]` prints).
- `[TERRAIN FB]` STILL did not print — the debug block threw again:
  `IllegalArgumentException: IntBuffer is not direct` at
  `endSodiumTerrainRendering` (line 1287). **LWJGL 2 requires DIRECT buffers
  for all GL calls** — `IntBuffer.allocate`/`ByteBuffer.allocate` are heap
  buffers and are rejected by `BufferChecks.checkDirect`.
- Fix (jar rebuilt 14:59, deployed): `BufferUtils.createIntBuffer(16)` +
  `BufferUtils.createByteBuffer(4)` (org.lwjgl.BufferUtils). No other
  heap-buffer GL calls remain in the debug code.
- `Error rendering chunk layer: SOLID/CUTOUT_MIPPED/CUTOUT/TRANSLUCENT` every
  30th frame is the debug exception propagating through `backend.end()` →
  `renderLayer`'s catch — expected until the block stops throwing; the terrain
  draw itself is unaffected.

### 10.2c Session 16:22–16:23 (third diagnostic run) + fix 16:26

- `after-sky colortex0 MAIN/ALT = 0.0,0.0,0.0,0.0`, `after-sky depthtex0 = 0.0`
  — unchanged: the sky writes nothing to either texture of the flipped set.
- `[TERRAIN FB]` STILL did not print — the debug block threw a third time, now
  at `glGetBoolean(GL_COLOR_WRITEMASK, colorMask)` (line 1291):
  `Number of remaining buffer elements is 4, must be at least 16`.
  **LWJGL 2 quirk #2: `glGetBoolean`/`glGetInteger`/`glGetFloat` all check for
  16 elements regardless of pname** — the colorMask ByteBuffer needs 16 bytes,
  not 4. (The viewport query passed this time — 16 ints.)
- Fix (jar rebuilt 16:26, deployed): `BufferUtils.createByteBuffer(16)` for the
  color mask. Also added `after-terrain depthtex0` readback to the `[TERRAIN FB]`
  block — comparing depth before/after the terrain pass shows whether the
  terrain writes depth at all.
- Remaining throwers in the block: none known — viewport (16 ints) and colorMask
  (16 bytes) now satisfy LWJGL 2's checks; the readbacks already work.

### 10.3 What the next run must answer

| Check | Question | Decides |
|---|---|---|
| `[TERRAIN FB] attachedTex` vs `colortex0Main/Alt` | which texture is really attached to the terrain FBO's color attachment 0 | FBO creation (`flippedAfterPrepare` / `createGbufferFramebuffer`) vs draw path |
| `[TERRAIN FB] viewport` vs `gbufSize` | render-scale mismatch? | `Pass.use()` viewport / render targets size |
| `[TERRAIN FB] colorMask` | color writes disabled? | state restore before the pass |
| `after-sky depthtex0` | does the sky write depth? | fragments at all vs color-only issue |
| `after-sky colortex0 ALT` | sky wrote into the flipped set? | readback target vs actual draw target |

### 10.4 Working hypothesis (unchanged)

Two independent draw paths — sky (game skybox + iris program) and terrain
(sodium multidraw + override program) — both fail to write colortex0. The
shared machinery (gbuffer FBO attachment set, viewport, clear, color mask) is
the prime suspect. The `[TERRAIN FB]` attachment/viewport/mask data is the
decisive next datapoint.

### 10.5 Notes

- `Error while parsing the block ID map entry for "block.10953"` (WARN, repeated)
  — Relictium block ID map; unrelated to the black screen, pre-existing.
- `[READBACK] after-final main framebuffer readback failed` — expected on the
  final pass (main FBO not readable there); not a bug.