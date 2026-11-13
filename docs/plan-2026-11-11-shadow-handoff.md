# Oculus 1.12.2 — shadow subsystem: state, defects, and work plan

Written 2026-11-11, at the end of the session that fixed the shadow model-view translation.
Intended audience: **another AI or engineer picking this up cold**. Read this file top to bottom
before touching anything. It is deliberately explicit about what is proven, what is guessed, and
what has already been disproved, because most of the time lost in this port was lost to
re-discovering things that were already known.

Companion files (do not duplicate them, read them):

| File | Why you need it |
| --- | --- |
| `docs/evidence-log.md` | Chronological verified findings, 190 KB. Search it before investigating. |
| `docs/agent-handoff.md` | Resume point + the probe/cleanup list. |
| `docs/kanban.md` | Card IDs `D-*`, `P-*`, `B-*` used below. **Its "Checkpoint" table is stale.** |
| `docs/iris-parity-matrix.md` | Per-symptom `D1..D12` parity notes. |
| `AGENTS.md` | Repository rules. This document does not override it. |

---

## 0. TL;DR for the next AI

1. The shadow **maths is correct and verified**; do not re-derive it. The last bug was that the
   matrix was never *written* correctly (`PoseStack.pose()` returns a copy). That is fixed and
   proven in-client.
2. What remains on shadows is **sampling quality** (blocky silhouettes, random per-block darkening)
   and **unimplemented features that feed the shadow pass** (`shadowcomp`, custom images, raw
   textures, biome uniforms).
3. The highest-value next steps, in order: **S-1/S-2 (shadow acne + filtering, one probe each)**,
   then **B-03/B-04 (shadowcomp + images)**, then **BiomeUniforms**, then `framemod8`.
4. Never trust a mutation through `PoseStack.last().pose()`; see §5.1.
5. One change, one client run, one `log-probe`. Do not batch fixes.

---

## 1. Environment (exact, do not guess)

Working copy — note the trailing underscore:

```
I:\MINECRAFT_MODS\Oculus-1.12_
```

Deploy target:

```
G:\Minecraft\game\home\Forge 1.12.2\mods\
```

Build (Java 8 Zulu, `JAVA_HOME=N:\Programs\Java_8_ZULU`):

```
.\gradlew.bat clean compileJava
.\gradlew.bat reobfJar
```

- Deploy **only** `build\libs\oculus-mc1.12.2-0.1.jar` (the reobf jar). Never the `-all` (shadow)
  or `-dev` jar: their names are MCP, the runtime is SRG, and a wrong jar produces
  `@Shadow ... was not located`, which looks like a code bug.
- Back up the previous jar as `oculus-mc1.12.2-0.1.jar.bak-yyyyMMdd-HHmm` before copying.
- `compileJava` alone can lie (stale daemon reports UP-TO-DATE). Use `clean compileJava` when in
  doubt. `reobfJar` runs checkstyle.
- `gradle.properties` must keep `org.gradle.jvmargs = -Xmx3G -Dfile.encoding=UTF-8`. The source is
  UTF-8; a CP1251 daemon once mangled the three Unicode operator literals in `IrisOptions` and the
  game crashed at preInit. `cleans` fail with "Unable to delete directory" when a game JVM still
  holds `build\rfg\recompiled_minecraft-1.12.2.jar` — kill the game process, then `gradlew --stop`.
- Do not write source with a CP1251 code page. Ever.

Logs:

```
I:\MINECRAFT_MODS\Oculus-1.12_\launcher.log          (TLauncher console capture; sometimes lags)
G:\Minecraft\game\home\Forge 1.12.2\logs\latest.log  (authoritative, full session)
G:\Minecraft\game\home\Forge 1.12.2\crash-reports\
```

Use the `log-probe` agent rather than reading `latest.log` by hand (it can be 20 MB).

Reference trees — **both may be read, and they disagree sometimes; report both when they do**:

| What | Path | Use it for |
| --- | --- | --- |
| **Port baseline: Iris/Oculus 1.16.5** | `I:\MINECRAFT_MODS\Oculus_forked_1_12\Oculus-1.16.5` | **Verified present 2026-11-11.** Primary source for port fidelity: same era, same algorithm. Note: an older note claimed this was deleted; only the `%TEMP%` copy was. |
| Newest Oculus (1.20.1) | `I:\MINECRAFT_MODS\Oculus\src\main\java\net\irisshaders\iris` | How a feature is built today. Port the mechanism, not the signatures. |
| Newest Iris | `I:\MINECRAFT_MODS\Iris` | Behaviour cross-check. |
| Vanilla 1.12.2 MCP source | `I:\MINECRAFT_MODS\Relictium\build\rfg\minecraft-src\java\net\minecraft\` | Signatures, SRG names, visibility. |
| Sodium port (Relictium) | `I:\MINECRAFT_MODS\Relictium` | The terrain renderer the port draws through. |
| Shader packs | `I:\MINECRAFT_MODS\Shaders_examples` | 16 directories; packs as extracted. |
| Patched GLSL actually compiled | `G:\Minecraft\game\home\Forge 1.12.2\patched_shaders\` | What the pack really ran, after preprocessing. |

---

## 2. Rules that must not be relaxed

1. Status vocabulary only: `implemented`, `partially implemented`, `parsed only`, `compiled only`,
   `unverified`, `verified <date>`, `DEAD <what was refuted>`.
2. A green build is not a working feature. Say what compiles and what is still unverified.
3. No stubs, no "close enough", no claiming readiness. If it is not done, write that it is not done.
4. Verify the instrument before the code. A probe once copied its readback into a discarded buffer
   and a whole session of conclusions was invalid. A tag that never fires means the *probe
   condition* is suspect first.
5. One global rate limiter per probe (~5 s). Per-program and per-slot limiters have failed twice
   here because alternating handles bypass a single slot.
6. Mark every probe `TEMPORARY`, tag every line with `[...]`, and add it to the cleanup list in
   `docs/agent-handoff.md` at the moment you insert it.
7. Do not resurrect `DEAD` entries. The list is in §6.

---

## 3. What is verified right now (2026-11-11)

### 3.1 Build and deploy

- `oculus-mc1.12.2-0.1.jar`, 3 223 346 B, deployed 23:41, backup `.bak-20261111-2341`.
- `ShadowMatrices$Tests` (the class's own self-tests, 1.16.5's expected values) **all four pass**.
- In-client run 23:45–23:51, Sildur's Vibrant Extreme v1.541, **no crash**, clean `Stopping!`.

### 3.2 The shadow model-view bug (fixed and verified)

The shipped matrix had **no translation at all** — neither `translate(0,0,-100)` nor the grid snap.

Measured before the fix, 8 samples, Sildur's, `hpl=110 res=1024 int=2.0 sun=-40`:

```
mv3=(0.0, 0.0, 0.0)
uvCam=(0.5, 0.5, -1.9532442E-4)      # = 0.5*pj[14]+0.5, i.e. the transform was rotation-only
```

Measured after the fix, 65 samples:

```
[23:46:10] mv3=(0.49054712, 0.13876471, -100.62009)  glMv3=(0.49054712, 0.13876471, -100.62009)
[23:46:15] mv3=(-1.6061811, 0.9890943, -99.44716)    glMv3=(-1.6061811, 0.9890943, -99.44716)
...
[23:51:31] mv3=(0.7712362, 2.6474202, -101.04188)    glMv3=(0.7712362, 2.6474202, -101.04188)
```

`mv3` non-zero in all 65 lines, |z| ≈ 100 throughout, and `glMv3` identical to `mv3` in every
line (so the uniforms and the GL state agree). `[SHADOW] pass done: be=<1..21> err=0` throughout.

Root cause and the exact wrong-line numbers: §5.1.

### 3.3 Custom uniforms (from the same session)

- The expression engine runs: `Starting custom uniform resolving` once per pack load, 14 packs.
- 96 of 107 resolution failures are one missing class: `BiomeUniforms`
  (`biome` 67, `biome_category` 12, `biome_precipitation` 8, `temperature` 5, `rainfall` 1,
  `darknessFactor` 3). See S-5.
- The other 11 are all `framemod8` (`Variable shadows build in uniform`). See S-4.
- `Duplicate uniform` warnings are upstream-faithful, not a bug.

---

## 4. Shadow pipeline map (where to look)

All paths relative to `src\main\java\net\coderbot\iris\`.

| Stage | File:line | Notes |
| --- | --- | --- |
| Pass entry / FBO + viewport | `pipeline/DeferredWorldRenderingPipeline.java:1673-1699`, `Pass.use():2257-2297` | Shadow pass gets a `Pass` whose framebuffers **are** the shadow FBOs (`createPassInner` `:786-790`, `:327-337`). Viewport is forced to `0,0,shadowMapResolution,shadowMapResolution` (`:2264-2265`). |
| Depth clear per frame | `DeferredWorldRenderingPipeline.java:931-962` | `clear(GL_DEPTH_BUFFER_BIT)` on `getDepthSourceFb()`, then `shadowClearPasses`/`shadowClearPassesFull`, then `shadowComputes` dispatch (`:946-950`). |
| Matrix build | `pipeline/ShadowRenderer.java:154-167` → `shadow/ShadowMatrices.java:43-96` | `createShadowModelView` uses `CameraUniforms.getUnshiftedCameraPosition()` and `CelestialUniforms.getShadowAngle()`. |
| Matrix use (GL) | `ShadowRenderer.java:325-365` `setupGlState` | Loads projection via `IrisRenderSystem.setupProjectionMatrix`, model-view **absolutely** (`pushMatrix`, `loadIdentity`, `multMatrix`), disables culling, restores in `restoreGlState` `:367-377`. |
| Matrix use (chunks) | `shadows/ShadowRenderingState.java:54-60` | Returns `P * S` for the sodium chunk programmes; consumed by `MixinGameRendererContext:21-28`. |
| Terrain draws | `shadows/RenderGlobalLevelRenderer.java:80-84` | Forwards to Relictium's `renderBlockLayer(layer, partialTicks, 0, cameraEntity)`; Relictium derives camera-relative chunk offsets from the entity. |
| Entity / block-entity draws | `ShadowRenderer.java:385-491` | `RenderManager.renderEntityStatic` through the fixed-function stack; `[SHADOW] be=` counts these. |
| Sampler configuration | `ShadowRenderer.java:188-239` | Per-sampler `PackShadowDirectives.SamplingSettings`: mipmap passes, `MIN/MAG` filter (`LINEAR` unless `nearest`), compare mode `0x884E` only when `hardwareFiltering`. |
| Shadow sampler names | `samplers/IrisSamplers.java:82-126` | `shadowtex0/1`, `shadow`, `watershadow`, `shadowcolor/0/1`, `shadowtex0HW/1HW` (only if `isHardwareFiltered`). |
| Targets | `shadows/ShadowRenderTargets.java:48-90` | Depth textures = `DepthBufferFormat.DEPTH` (`GL_DEPTH_COMPONENT`), size = pack resolution. |
| Directives / defaults | `shaderpack/PackShadowDirectives.java:34-71,275-290` | Defaults: res **1024**, `distance` **160**, `intervalSize` **2.0**, `nearest=false`, `hardwareFiltering=false`. |

Things a 1.12.2 port must do that upstream does not (already implemented — do not "fix" them):

- Replace the camera matrix instead of multiplying: `loadIdentity()` + `multMatrix(S)` in
  `setupGlState`. Multiplying leaves `camera * S`, and shadows swing with camera rotation.
- Keep the shadow frame index disjoint (`| 0x40000000`) from the main pass, or Relictium's chunk
  graph culler marks everything visited and the main pass renders one chunk.
- Drive the fixed-function matrix stack: entities, block entities and vanilla-form pack shaders
  read `ftransform()`; 1.16.5 has a `PoseStack` argument instead.

---

## 5. Fixed defects (do not re-investigate; read to avoid repeating the trap)

### 5.1 `PoseStack.Pose.pose()` returned a copy — both shadow translations were discarded

`compat/sodium/wrapper/vertex/PoseStack.java`. `Pose.pose()` repacks Relictium's `repack.joml`
matrix into the vendored JOML and returns a **new object**. `ShadowMatrices` did:

```java
target.last().pose().setIdentity();                              // discarded
target.last().pose().multiply(Matrix4f.createTranslateMatrix(0,0,-100)); // discarded
target.last().pose().multiply(Matrix4f.createTranslateMatrix(ox,oy,oz)); // discarded
```

Only `mulPose` survived, because it routes through `MatrixStack.rotateX/Y/Z` on the live entry.
Net result: matrix = pure rotation, translation column exactly `(0,0,0)`.

Fix: added `PoseStack.setIdentity()` (in-place reset of the live entry, model + normal) and used
`PoseStack.translate(...)` for both translates (→ `MatrixStack.translate` → `translateCustom` →
`M * T`). Composition order preserved: `translate(0,0,-100)`, `rotX(90)`,
`rotZ(skyAngle*-360)`, `rotX(sunPathRotation)`, then the snap.

Verification: `ShadowMatrices$Tests` "model view at dawn" expects 4th column
`(0.38002151, 1.0264281, -100.44631)`; it now passes. It failed before.

**Rule for the next AI:** any mutation via `.pose()` is a no-op. Reads are fine (`pose()` copies
*out*). If you need to change a stack matrix, add a method to `PoseStack`.

### 5.2 `createPerspectiveMatrix` had `m33 = 1.0` instead of `0.0`

`shadow/ShadowMatrices.java:28-41`. A perspective matrix must have `m33 = 0`; with `1.0` the `w`
becomes `-z + 1` instead of `-z`. Only packs that request a perspective shadow projection
(`shadowFov`) are affected. Fixed; the self-test now passes.

### 5.3 Custom-uniform startup crash (encoding)

Three Unicode operator aliases in `parsing/IrisOptions.java` were decoded as CP1251 by the Gradle
daemon (`-Dfile.encoding=windows-1251`), collapsing them to three strings sharing the first
character, which tripped stareval's `map.size() > 2` guard. Aliases removed; `gradle.properties`
forces UTF-8. **Do not re-add Unicode operators.**

---

## 6. DEAD hypotheses — do not resurrect without naming what you overturn

| Date | Refuted | Evidence |
| --- | --- | --- |
| 2026-11-11 | "The shadow view is world-anchored / does not follow the player" | `[SHADOWX]` `uvCam` stayed (0.5,0.5) across 8 samples while the camera moved ~170 blocks. |
| 2026-11-11 | "The shadow matrix maths is wrong / the grid-snap formula is wrong" | `ShadowMatrices$Tests` matches 1.16.5's expected vectors; the file is a verbatim 1.16.5 copy. |
| 2026-11-11 | "The crash is a stareval logic bug" | Same stareval in newest Oculus; the port fed it same-first-char strings because of the build encoding. |
| 2026-11-09 | "Destination NaN", hand semi-transparency root cause | see `evidence-log.md` |
| 2026-11-11 | "previous matrices / `previousCameraPosition` missing or advancing faster than a frame" | static evidence in `evidence-log.md` |
| | "fullscreen `gl_FragDepth`", "GL 1282 leaves the shadow pass", "wrong `sunPosition` for BSL (dot 0.99999981)", "shadow map as the day killer", "foreign VAO/buffer after toggle" | `evidence-log.md`, `architect-handoff-full.md` |

---

## 7. Open defects

Ordered by expected value. Size: **S** ≤ 1 file / low risk, **M** = parser + one renderer path,
**L** = new GL subsystem.

### S-1 (P1, S/M) Random per-block darkening on flat lit surfaces ("blocks darker for no reason")

**Symptom.** On snow and other flat, well-lit surfaces, individual 1×1 blocks are darker than their
neighbours with no visible cause; the pattern is not a silhouette and does not move with the sun
in an obviously wrong way. Seen in the 23:47 Sildur's run (screenshots), after the matrix fix.

**Leading hypotheses, in order:**

1. **Shadow acne / self-shadowing.** The pass disables backface culling
   (`ShadowRenderer.setupGlState` → `disableCull()`) and applies no polygon offset, so front faces
   write depth; the pack's own bias is computed for a different depth span than ours.
2. **Depth span mismatch.** Our ortho is `near=0.05, far=256` *hardcoded*
   (`ShadowMatrices.java:10-11`), independent of `hpl`. With `hpl=110` (Sildur's) or 512 (Solas
   ULTRA) the pack's `shadowDistance`-derived bias no longer matches the actual depth range.
   Note: newest Oculus has the same constants, so this is pack-expected on modern Iris too — verify
   before "fixing"; the 1.16.5 tree is the authority here.
3. **Precision.** `ShadowRenderTargets` uses `DepthBufferFormat.DEPTH` (`GL_DEPTH_COMPONENT`,
   driver-chosen, usually 24-bit). Fine in principle; check the driver did not pick 16-bit.
4. **Wrong excepted micro-geometry**: snow layer / grass side quads writing depth twice.

**Instrument (add one, not three):** extend `shadowAnchorProbe` with a *depth comparison*:
project the player's feet, sample `shadowtex1` at that UV on the CPU (readback the depth texture
once per 5 s with `glGetTexImage` into a 1×1 region, or read the whole map once and store it), and
print `storedDepth` vs `analyticDepth = projectToShadowMap(...).z`. A constant offset = bias needed;
a noisy offset = precision; `storedDepth == 1.0` = nothing was rendered there.

**Acceptance:** with the measured bias applied as `glPolygonOffset(factor, units)` (or
`glEnable(GL_POLYGON_OFFSET_FILL)`), the per-block darkening disappears and no peter-panning is
introduced at block contacts. If the bias has to be large (> ~4 texels), stop: the depth span is
wrong, go to hypothesis 2.

**Do not:** add a random dither, clamp depth in the pack, or disable shadows for terrain. Those
hide the defect.

### S-2 (P1, S) Blocky, stair-stepped shadow silhouettes

**Symptom.** Mountain/tree shadows have hard 1-block-ish staircase edges even at 1024×1024 over a
110 m half-plane (≈0.21 m/texel), which should not be visible at that granularity.

**Hypotheses:**

1. **Filtering not applied as the pack expects.** `configureSampler` sets `LINEAR` only when
   `!settings.getNearest()` (default `nearest=false` → linear). But if `hardwareFiltering` is false,
   the depth texture has **no compare mode**, so a pack using `shadow2D`/`sampler2DShadow` gets
   per-texel binary results and PCF degenerates into hard steps.
2. **Compare mode set without a compare function.** `ShadowRenderer.java:211-213` sets
   `GL_TEXTURE_COMPARE_MODE = GL_COMPARE_REF_TO_TEXTURE` but never sets
   `GL_TEXTURE_COMPARE_FUNC`. The default is `GL_LEQUAL`, which happens to be right; verify.
3. **Pack requests `shadowtex0HW`** but `isHardwareFiltered(0)` is false because the pack sets
   `shadowHardwareFiltering` only in a profile we did not resolve.
4. **The shadow map is fine** and this is simply Sildur's look at 1024 with its own PCF disabled —
   compare against a reference screenshot before changing anything.

**Instrument:** print, once per pack load, the resolved `SamplingSettings` for depth samplers 0 and 1
(`mipmap/nearest/hardwareFiltering/format`) plus `glGetTexParameter` readback of
`MIN/MAG_FILTER`, `COMPARE_MODE`, `COMPARE_FUNC` for `shadowtex0`/`shadowtex1`. That distinguishes
1–3 from 4 without a screenshot argument.

**Acceptance:** the readback matches the directives; if it does, S-2 is a pack quality setting and
must be documented as such, not "fixed" by forcing linear filtering.

### S-3 (P2, M) Photon: the screen shows several copies of the render at different scales

**Symptom.** Photon v1.4 renders what looks like 2–4 tiled copies of the scene.

**Hypotheses:**

1. A render target is created at the wrong size relative to what the shader assumes. Photon declares
   `size.buffer.colortex4 = 192 108`, `colortex6/7/14 = 0.5 0.5`, `colortex8 = 512 512`, and
   **repeats `colortex9`/`colortex10` at 1.0 / 0.5 / 0.333 / 0.25** (profile variants).
   `size.buffer.*` *is* parsed and wired (`ShaderProperties.java:177-186` →
   `PackDirectives.getTextureScaleOverride:235-259` → `RenderTargets:41,154`), so the question is
   whether the **active** override is the right one and whether the textures are actually created at
   that size.
2. Sampler wrap is `REPEAT` on a target the shader samples with UVs > 1 → tiling instead of
   clamping. Check `addDynamicSampler` defaults for render targets.
3. A `composite` pass runs with the wrong viewport (`scale.<pass>`), so a pass that expects
   full-screen draws into a smaller region and the rest of the frame keeps stale content.

**Instrument:** after target creation, log each `colortexN` size
(`glGetTexLevelParameteriv(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH/HEIGHT)`) and compare with the pack's
directive for that buffer. Then log one line per composite pass with the viewport actually set.

**Acceptance:** every buffer size equals the directive resolved for the active profile; no tiling.

**Note:** this is not a shadow bug and must not be mixed into a shadow change.

### S-4 (P2, S) `framemod8` is shadowed by a built-in uniform

11 pack loads fail with `Variable shadows build in uniform: framemod8`. The port still registers a
built-in **int** `framemod8` in `uniforms/SystemTimeUniforms.java:29-30` (inherited 1.16.5 hardcode
with the "Don't hardcode framemod8 here for Sildur's" TODO), and
`CommonUniforms.addNonDynamicUniforms:117` feeds it into the expression holder, so
`CustomUniforms.addVariable:185` rejects the pack's own `uniform.float.framemod8`.

Newest Oculus has **no `framemod8` anywhere** under `src/main/java`; its `SystemTimeUniforms`
registers only `frameCounter`, `frameTime`, `frameTimeCounter`. So the hardcode is the divergence.

**Work:** delete the `framemod8` registration, then reconcile the two shims that exist only to serve
it: `ProgramUniforms.java:271` (`|| name.equals("framemod8")`) and `:341-342`
(`addFloatFrameMod8Uniform`). Check the 1.16.5 tree to see whether a 1.12.2-relevant pack needs the
int→float promotion; Sildur's declares it as `uniform.float.framemod8 = frameCounter % 8` in
`shaders.properties`, so with the builtin gone the pack's own expression provides it.

**Acceptance:** zero `Variable shadows build in uniform: framemod8` lines; Sildur's still shows
animated shadow jitter if the pack expects `framemod8`.

### S-5 (P1, M) `BiomeUniforms` is not ported

96 of 107 custom-uniform failures in the 14-pack run. Names: `biome`, `biome_category`,
`biome_precipitation`, `temperature`, `rainfall`, `darknessFactor`.

Newest Oculus registers it in `CommonUniforms.addNonDynamicUniforms:120`. The port has no class.
Every biome-dependent fog/water/sky expression in BSL, Complementary, Solas, Pastel, Sildur's and
E-LITE silently falls back to "broken expression" (warning, not crash).

**Work:** port `BiomeUniforms` from `I:\MINECRAFT_MODS\Oculus` (it reads the biome at the camera and
maps to the enum ids the packs compare against). 1.12.2 has `BiomeGenBase` / `WorldChunkManager`;
confirm names with `mc-source` — do not guess `Biome.getIdForBiome`-style APIs.

**Acceptance:** the six names resolve; `Failed to resolve uniform` count for those names drops to 0.
Keep an eye on `BIOME_PALE_GARDEN` — 1.12.2 has no pale garden; the constant must resolve to a value
that never matches rather than failing to parse.

### S-6 (P2, S) Two packs fail to load: `ClosedFileSystemException`

`RenderPearl v2.8.0-beta.4` and `Shrimple_v0.12`:

```
java.nio.file.ClosedFileSystemException
  at net.coderbot.iris.shaderpack.IdMap.readProperties(IdMap.java:103)
  at net.coderbot.iris.shaderpack.ShaderPack.<init>(ShaderPack.java:273)
  at net.coderbot.iris.Iris.loadExternalShaderpack(Iris.java:295)
```

The pack zip `FileSystem` is closed before `IdMap` reads from it. Independent of the shader
pipeline. Fix the lifetime (read IdMap inside the pack-open scope, or copy the needed bytes).

### S-7 (P2, S) Same `pose()`-copy trap in `MixinModelViewBobbing`

`Mixins/MixinModelViewBobbing.java:40` (`pose().setIdentity()`) and `:66`
(`pose().multiply(bobbingEffectsModel)`) mutate the discarded copy exactly like §5.1. Suspect for
missing/incorrect view bob and the held-item matrix. Not touched yet. Fix it with `PoseStack`
methods (`setIdentity`, and a new multiply API) — not by reordering.

### S-8 (P2, M/L) Features the shadow pass is supposed to call but does not

From `docs/kanban.md`, still open and **directly visible as missing shadows/coloured light**:

| Card | What | Affects |
| --- | --- | --- |
| B-03 | `shadowcomp.csh` is parsed but **never dispatched**; `getShadowCompCompute()` has no call site. Modern Iris dispatches it (`IrisRenderingPipeline.java:461-462` → `ShadowCompositeRenderer`); 1.16.5 did not, so this is a modern-parity gap. | Complementary VERYHIGH/ULTRA, Photon, Bliss (coloured-lighting floodfill, coloured shadows) |
| B-04 | `image.<name>` directives not parsed at all; `voxel_img`/`floodfill_img*` never created. Modern Iris parses them at `ShaderProperties.java:514-570` (`ImageInformation`, limit 16), gated by `FeatureFlags.CUSTOM_IMAGES`. | Complementary, Noble, Bliss, Reverie |
| B-05 | Raw `TEXTURE_1D/2D/3D` `.bin` custom textures rejected; `CustomTextureData.RawData*` never instantiated. | Mellow (`gaux3` worley 64³), Sundial, Photon |
| B-06 | `gbuffers_block_translucent` / Photon's `gbuffers_particles*` have no `ProgramId`, so those draws fall back to another program. | Bliss, Photon, Noble |

B-03 + B-04 are one slice: images feed the shadow-composite compute, and without both the floodfill
produces nothing. Do not do one without the other and declare victory.

### S-9 (P3, S) `[TERRAIN FB] err=1282` on the first frames

Three `GL_INVALID_OPERATION` lines at 23:46:10, none afterwards; draw count in that frame was 0.
Self-clearing but unexplained. Capture `glGetError` immediately around the terrain FBO bind and the
first chunk-program bind to localise it. Low priority, but do not leave it in the log as noise —
a real 1282 elsewhere would be invisible.

### S-10 (P3, S) Dead probe tags

`[SYNC DEBUG]`, `[TERRAIN MATRIX]`, `[SKY FB]` never fired in 26 minutes of play. Either unreachable
or their condition is wrong. A tag that never fires must not be read as "no problem". Either repair
or delete them.

---

## 8. Instrumentation: what exists, how to add one

Existing tags (grep the source before adding a new one):

`[SHADOWX]` (new, temporary, 5 s) — shadow anchor probe, see §5.1.
`[SHADOW]` (5 s) — `pass done: be=<n> err=<gl>`; `be=never-entered` means `renderShadows` returned
early (shadow distance 0). `[SHADOWPROG]`, `[SHADOWCFG]`, `[SHADOWBIND]`, `[SHADOWDEPTH]` exist in
the archive notes; check whether they are still in the tree before relying on them.
`[GL LIMITS]`, `[TERRAIN PROG]`, `[TERRAIN FB]`, `[DRAW COUNT]`, `[READBACK]`, `[DEPTH]`, `[HAND*]`,
`[ATLAS BIND]`, `[COMPOSITE]`, `[FINAL]`, `[CLIPINIT]`, `[CULL]`, `[CHUNKGRAPH]`, `[TERRAIN FEED]`,
`[ENTPROBE]`.

Rules for a new probe (from `AGENTS.md`, learned the hard way):

1. One **global** static timer, ~5 s. Not per program, not per slot.
2. Every line starts with a bracketed tag so `log-probe` can select it.
3. Mark it `TEMPORARY` at the insertion point and add it to the cleanup list in
   `docs/agent-handoff.md` in the same edit.
4. State, before you run the client, which observation would kill your hypothesis.
5. Prefer a **number that can be wrong**: "uvCam=(0.5,0.5,≈0)" proved more in one run than a
   session of source reading.

Trap catalogue (each cost a session here):

- `readPixels` into a buffer that is then discarded → every value is zero.
- A probe that names a sampler `tex` while the pack's patched shader calls it `texture` → tag never
  fires.
- `Matrix4f.store(FloatBuffer)` in the vendored JOML writes **absolute** at `buffer.position()` and
  never advances it. `flip()` after `store()` gives an empty buffer and `glMultMatrix` rejects it
  with "Number of remaining buffer elements is 0". Use `rewind()`.
- `PoseStack.Pose.pose()` returns a copy (§5.1).
- `clean` fails while a game JVM holds `build\rfg\recompiled_minecraft-1.12.2.jar`.

---

## 9. Test protocol

One pack per run. Never change two things between runs.

For shadows specifically:

1. Load the pack, `/time set 4000`, stand still 10 s.
2. Walk ~30 blocks in one direction, 10 s.
3. Look at a block edge and a flat snow/stone surface; screenshot both.
4. Quit normally (the log must end with `Stopping!` — a hard kill loses the tail).
5. `log-probe`: `[SHADOWX]`, `[SHADOW]`, `Failed to resolve uniform`, `err=`, plus any tag you added.

Pack matrix for shadow work (all verified to load):

| Pack | Profile | Why |
| --- | --- | --- |
| Sildur's Vibrant Extreme v1.541 | default | hpl=110, `sunPathRotation=-40`, no `shaders.properties` shadow directives; the current acne reference. |
| Complementary Reimagined r5.5.1 | HIGH | Shadow look that the user calls correct; control for S-1/S-2. |
| Solas v3.9 | HIGH | Second "correct" control. |
| Mellow v3.5 | default | Complementary lineage but broken → best discriminator for S-1/S-2. |
| Photon v1.4 | high | S-3 tiling; also B-03/B-05/B-06. |

If Mellow and Complementary disagree on the same geometry and time, the difference is in what the
packs declare, and the pack's `shaders.properties` + the uniform values they read are the place to
look — not the shared code path.

---

## 10. Invariants — do not regress these

1. Deploy only the reobf jar; keep the `.bak-yyyyMMdd-HHmm` backup.
2. `ShadowMatrices$Tests` must stay green. Run it offline after touching any matrix code:
   ```
   java -cp build\classes\java\main;libs\relictium-1.2.0-dev.jar;<guava jar> net.coderbot.iris.shadow.ShadowMatrices$Tests
   ```
   (guava is needed only because Relictium's `MatrixStack` uses `Queues`.)
3. Shadow FBO and viewport are set in `Pass.use()`, not in `prepareRenderTargets`.
4. Shadow depth is cleared every frame (`DeferredWorldRenderingPipeline:940-942`).
5. The shadow model-view is loaded **absolutely** (`loadIdentity` + `multMatrix`) because the
   1.12.2 hook runs after `EntityRenderer.setupCameraTransform`.
6. Shadow frame index stays `| 0x40000000`.
7. Chunk geometry is camera-relative (Relictium); the shadow model-view must not add a camera
   translation of its own.
8. `gradle.properties` keeps UTF-8; no non-ASCII string literals in ported source.

---

## 11. Recommended execution order

| # | Item | Size | Acceptance |
| --- | --- | --- | --- |
| 1 | S-2 sampler readback probe (no code change) | S | Resolved settings + `glGetTexParameter` match, or the mismatch is named |
| 2 | S-1 depth-comparison probe, then bias/span fix | S–M | No per-block darkening; no peter-panning |
| 3 | S-4 `framemod8` removal + shim reconciliation | S | Zero shadowing errors; Sildur's unchanged otherwise |
| 4 | S-5 `BiomeUniforms` | M | 96 failures gone; biome fog colours appear |
| 5 | B-03 + B-04 together | M | `[SHADOWCOMP]` N>0; floodfill non-zero; no GL 1286 |
| 6 | S-3 Photon target sizes | M | No tiling |
| 7 | S-6 `IdMap` zip lifetime | S | RenderPearl and Shrimple load |
| 8 | S-7 bobbing `pose()` trap | S | Hand/bob matrix non-identity |
| 9 | B-05 raw textures, B-06 program ids | M | Mellow `gaux3`, Photon particles |
| 10 | S-9, S-10 cleanup | S | `err=1282` explained; dead tags removed |

Rationale: 1–2 are read-only measurements on the exact symptom the user is complaining about; 3–5
remove whole classes of noise from the logs so later work can be judged; 5 is the largest visible
payoff for Complementary/Photon; 6–10 are independent.

---

## 12. Open questions for the human

1. S-1: is the darkening *stable* when you stand still, or does it flicker frame to frame? Flicker
   points at depth precision/acne; stability points at a wrong depth comparison or a baked term.
2. S-1: does it move when you change `shadowMapResolution` in the pack's settings? If it scales
   with resolution, it is bias/texel-size related.
3. S-2: is Sildur's shadow quality in any way better with `SHADOW_QUALITY`/`shadowMapResolution`
   raised to 2048? That separates "port bug" from "pack at 1024".
4. S-3: does Photon's tiling change when its resolution/profile changes?
5. Which pack is the acceptance reference for "shadows look right"? The user named Complementary
   and Solas.

---

## 13. Changelog of the last three deploys (for orientation)

| Time | Jar size | What |
| --- | --- | --- |
| 16:18 | 3 221 908 B | Unicode operator aliases removed (crash fix), UTF-8 gradle JVM |
| 23:13 | 3 223 334 B | `[SHADOWX]` probe added (`ShadowRenderer.shadowAnchorProbe`) |
| 23:41 | 3 223 346 B | Shadow model-view translation fixed (`PoseStack.setIdentity`, stack-level `translate`); perspective `m33` fixed |

All three are reobf jars; backups exist next to each in the mods folder.
