# Master Fix Plan — All 7 Issues (2026-09-01)

Ordered by dependency. Issue 2 is DONE. Each step: what, why, kill-condition, risk.

---

## Issue 2: Item drops / objects on floor — solid white squares
**Status: VERIFIED WORKING (user confirmed 2026-09-01)**
**No further action needed.**

---

## Issue 7: Mob shadow = atlas texture + no AO/shadows on models
**Priority: HIGH — related to Issue 4, fix first**

### What
Entities in the shadow pass render without a shadow gbuffer program bound.
`matchPass()` returns early when `isRenderingShadow=true` → no `Pass.use()` → no
`program.use()`. The comment at ShadowRenderer:467-473 says the program should be
bound reactively by `MixinRenderManager → GbufferPrograms.beginEntities →
syncProgram()`, but `syncProgram()` calls `matchPass()` which returns early.

Result: entities render with fixed-function pipeline in the shadow pass. Depth
may or may not be written depending on GL state. The "atlas" artifact comes from
the shadow pass sampling the atlas texture (unit 0) for its color output because
no shadow-specific texture is bound.

### Fix
In `ShadowRenderer.renderShadows()`, BEFORE `rg.renderEntities()`:
1. Manually select and bind the shadow entity program from the `ProgramTable`.
   The table has entries for `RenderCondition.SHADOW` — use `table.match(SHADOW, inputs)`
   to get the correct pass, then call `beginPass(pass)` which binds both the shadow
   FBO (already bound) and the entity shader program.
2. After entity rendering, restore the previous state.

Alternatively (simpler): add a method to `DeferredWorldRenderingPipeline` that
binds the shadow entity pass directly, bypassing `matchPass()`'s guard. Something like:

```java
// In DeferredWorldRenderingPipeline
public void bindShadowEntityProgram() {
    if (shadowRenderer == null) return;
    // Match a pass for SHADOW condition — entity shader
    WorldRenderingPass shadowPass = table.match(RenderCondition.SHADOW, currentInputs);
    if (shadowPass != null) {
        beginPass(shadowPass); // binds FBO + program
    }
}
```

Then in `ShadowRenderer.renderShadows()`, call `pipeline.bindShadowEntityProgram()`
before `rg.renderEntities()` and `beginPass(null)` after.

### Kill-condition
`[SHADOWDEPTH]` center min drops below 1.0 when entities are near camera.
Entity shadow pixels visible on ground in shadow pass.

### Risk
If the shadow program outputs color (not just depth), entities will appear as
solid color in the shadow map. Need to check if the shadow program uses depth-only
output or alpha-to-coverage. Complementary's `shadow.vsh/fsh` typically writes
gl_FragColor → needs to be discarded or use `gl_FragDepth`.

---

## Issue 4: Terrain not visible
**Priority: HIGH — biggest visual impact**

### What
Terrain shader programs ARE created (handle=17/20), draw counts grow (0→16+),
but terrain is invisible. `GL_INVALID_ENUM (1282)` starts on first draw frame
and never clears. Terrain uses `glMultiDrawArraysIndirect` which requires
GL 4.3 or `ARB_multi_draw_indirect`.

### Root cause (hypothesis — needs verification)
The GL_INVALID_ENUM is likely from the indirect draw path. In GL compat profile,
`glMultiDrawArraysIndirect` may not be available. The `GlFunctions.INDIRECT_DRAW`
loader checks `capabilities.OpenGL43` then `GL_ARB_multi_draw_indirect` — if
neither is present, it throws. But the log shows no exception, so either:
1. GL 4.3 IS available (driver reports 4.6 compat) but some enum in the draw
   command buffer is wrong (format mismatch between what Sodium writes and what
   GL expects).
2. The GL_INVALID_ENUM comes from somewhere ELSE in the terrain path — possibly
   the terrain shader program trying to use a uniform/attribute that doesn't exist.

### Investigation steps
1. Add a probe on `glMultiDrawArraysIndirect` call site in Relictium to log
   the draw count, stride, and pointer on first call.
2. Check if the terrain FBO has the correct attachments (color + depth).
3. Check if the terrain program's `gl_Position` output is correct — is the
   modelview/projection matrix combination producing valid clip coordinates?
4. Check if `glEnable(GL_DEPTH_TEST)` is called before terrain draw.
5. Check if the terrain FBO's color attachment is actually readable by the
   composite pass (texture unit binding, format compatibility).

### Kill-condition
Terrain visible in-world with correct geometry. `GL_INVALID_ENUM` count stops
growing or is explained.

### Risk
If the issue is in the Relictium terrain rendering backend (not Oculus code),
we may need to modify Relictium. The `render-pipeline-analysis.md` §3.5 covers
the terrain flow in detail.

---

## Issue 3: Shader reload bugs
**Priority: MEDIUM**

### What
User says "Reload shaders cause different bugs that i told u earlier and u have
that info in file". From the docs (Cluster C):
- Entity glow after reload (additive blend state leaks)
- Player vanishes in 3rd person (wrong FBO state leaks)
- Unpredictable visual state

### Current state
11 reloads in the test session completed without crash or error. The `resetEntityGlState()`
fix was deployed for entity glow. But the user says bugs still exist after reload.

### Fix plan
Need the user to describe EXACTLY what bugs appear after reload that don't appear
on first load. The reload path is:
```
destroyEverything() → loadShaderpack() → preparePipeline()
```
This creates a brand new pipeline from scratch. If the first load works but reload
doesn't, the difference must be in GL state that persists across reload (not
pipeline state, which is fully recreated).

Possible remaining issues:
1. **VBO/VAO state**: Relictium's chunk render VAOs may not be re-bound after
   pipeline recreation → terrain draws to wrong buffer.
2. **Texture unit state**: `resetTextureState()` unbinds units 0-7, but there may
   be more units in use.
3. **Frame timing**: Reload happens mid-frame → partial state from old pipeline
   mixed with new pipeline.

### Kill-condition
User confirms reload produces identical visuals to first load.

### Risk
Low — reload is a well-defined path.

---

## Issue 6: Skybox issues (Complementary)
**Priority: MEDIUM**

### What
- Sky only visible from top, bottom is black
- Stretched texture high up
- Clouds mixed with vanilla (shader noise × vanilla noise)

### Root cause
The sky rendering in the shader pipeline does not correctly replicate vanilla's
`renderSky` projection (gluPerspective with sky-specific far plane). Three
disabled mixins address this:
- `MixinTweakFarPlane` — tunes far-plane for shader sky projection
- `MixinModelViewBobbing` — bobbing/hurt on modelview
- `MixinLevelRenderer_SunMoonToggle` — clears sun/moon per pipeline

All three are dead because their 1.16+ API targets don't exist in 1.12.2.

### Fix plan
Reimplement the three mixins targeting 1.12.2 APIs:

1. **MixinTweakFarPlane**: Hook `EntityRenderer.setupCameraTransform(float, int)`
   After vanilla sets up projection via `Project.gluPerspective()`, modify the
   far-plane value to match what the shader pack expects. This is a
   `@Inject(at = @RETURN)` on `setupCameraTransform`.

2. **MixinModelViewBobbing**: Hook `EntityRenderer.applyBobbing(float)` and
   `EntityRenderer.hurtCameraEffect(float)`. Apply the same bobbing/hurt
   transformations but under the shader pipeline's modelview matrix.

3. **MixinLevelRenderer_SunMoonToggle**: Hook `RenderGlobal.renderSky(float, int)`
   At the point where vanilla draws sun/moon quads, check if shaders are active
   and skip them (the shader pack renders its own sky).

### Kill-condition
Sky visible from all angles. No vanilla sun/moon overlay. Clouds match shader pack.

### Risk
The sky projection mismatch could also cause terrain near-plane clipping. Test
both simultaneously.

---

## Issue 1: remap = false accuracy
**Priority: LOW — correctness improvement**

### What
Many existing MC-targeting mixins use `remap = false`. Most are safe (only
`@Shadow` fields, no method injections). But some have `@Inject` into MC methods
and rely on `remap = false` → the injection silently never applies in production.

### Audit categories
1. **Safe (keep `remap = false`)**: Mixins targeting Relictium/Sodium classes,
   or MC mixins with only `@Shadow` fields and no `@Inject`/`@Redirect` by name.
2. **Dangerous (fix to `remap = true`)**: MC mixins with `@Inject(method = "...")`
   that need SRG remapping.
3. **Unknown (investigate)**: Mixins where `remap = false` might be intentional
   (e.g., targeting MCP-named methods that are NOT renamed in SRG).

### Known broken example
`MixinBufferSource` (targets `WorldVertexBufferUploader`, `remap = false`) — the
`draw` method injection silently never applies in production. This was the previous
sky/cloud hook before `MixinGlStateManager.iris$beforeDrawArrays` replaced it.

### Fix plan
1. Grep all `@Mixin` classes for `remap = false`
2. For each, check if it has `@Inject`, `@Redirect`, `@ModifyVariable`,
   `@ModifyArg` targeting a method by MCP name
3. If yes → change to `remap = true` (or remove `remap = false` which defaults
   to true)
4. If only `@Shadow` fields → keep `remap = false` (safe)
5. Rebuild and verify no mixin application errors

### Kill-condition
All MC-targeting mixins with method injections have `remap = true` (or default).
Production log shows no "was not located in" or silent non-application.

### Risk
Low — but changing remap on a working mixin could break it. Test each change.

---

## Issue 5: Multiple reloads cause crash / memory leak
**Priority: LOW — needs reproduction**

### What
User says "Many reload shaders by R cause crash and memory leak."

### Current state
11 reloads in the test session completed without crash or memory error. The
reload path (`destroyEverything` → `loadShaderpack` → `preparePipeline`) creates
a brand new pipeline and destroys the old one. `destroy()` releases all GL
resources (FBOs, textures, renderbuffers, programs).

### Possible causes
1. **GL resource leak**: Some resource created per-frame (e.g., readback buffers)
   is not freed on pipeline destroy.
2. **Java heap leak**: The old pipeline object is not GC'd because something
   holds a reference (event listener, mixin state, static field).
3. **Native memory**: LWJGL `Buffer` allocations not freed via `MemoryUtil.memFree`.
4. **Mixin state**: If mixins cache pipeline references in static fields, reload
   creates new pipelines but old references persist.

### Investigation
1. After N reloads, run `jstat -gc <pid>` to check heap usage trend.
2. Check if `DeferredWorldRenderingPipeline.destroy()` is called on the correct
   instance (the old one, not the new one).
3. Check if `FullScreenQuadRenderer` or other singletons retain old FBO references.
4. Check if `Iris.getPipelineManager().getPipeline()` returns the new pipeline
   after reload.

### Kill-condition
20+ reloads produce no OOM, no crash, stable memory.

### Risk
Low — but may require adding `System.gc()` hints or explicit buffer freeing.

---

## Execution order

| Step | Issue | Action | Deploy |
|------|-------|--------|--------|
| 1 | #7 | Shadow entity program binding | ✓ |
| 2 | #4 | Terrain GL_INVALID_ENUM investigation + fix | ✓ |
| 3 | #3 | Reload bug diagnosis (need user's exact symptoms) | ✓ |
| 4 | #6 | Reimplement 3 disabled sky mixins | ✓ |
| 5 | #1 | Audit remap=false across all MC mixins | ✓ |
| 6 | #5 | Reload memory leak investigation | ✓ |

Each step: fix → build → deploy → user test → log-probe → next.
