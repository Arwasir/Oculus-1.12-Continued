# Shader-pack compatibility Kanban — Oculus 1.12.2

Mission: make Oculus 1.12.2 (Forge) **mostly compatible with the shader packs that work on modern
Sodium + Iris**, without faking unimplemented behaviour. A pack "works" only when it loads and renders
the same effect graph as on the reference; statuses below are explicit about what was proven.

Reference trees (priority set by the user, 2026-11-10):
- **Behaviour:** `I:\MINECRAFT_MODS\Iris` — newest Iris, always; `common\src\main\java\net\irisshaders\iris`.
- **Implementation ideas:** `I:\MINECRAFT_MODS\Oculus` — newest Oculus, **1.20.1 / Forge 47.1.105**;
  `src\main\java\net\irisshaders\iris`. Check here first for *how* to build a feature, but it targets
  newer Forge/NeoForge APIs that may not exist on 1.12.2: port the mechanism, not the signatures.
- **Port baseline / 1.16.5:** `I:\MINECRAFT_MODS\Oculus_forked_1_12\Oculus-1.16.5` — still on disk
  (MC 1.16.5, Forge 36.2.29); only the temporary `%TEMP%\opencode\iris-upstream` copy was deleted.
- Packs audited: `I:\MINECRAFT_MODS\Shaders_examples` (16 directories, 15 real packs + 1 resource pack).

Status vocabulary: `implemented` · `partially implemented` · `parsed only` · `compiled only` ·
`unverified` · `verified <date>` · `DEAD <what was refuted>`.

---

## Checkpoint

| Item | Value |
| --- | --- |
| Last deployed (working) jar | `oculus-mc1.12.2-0.1.jar`, 09.11.2026 21:46, 3 076 592 B |
| Binary checkpoint | `oculus-mc1.12.2-0.1.jar.bak-20261110-1414-checkpoint` (same bytes) |
| Source checkpoint | commit + tag `checkpoint-2026-11-10` **once `compileJava` passes** (tree contains the untested `[HANDUNI]`/`c5` probes) |
| Scope actually verified on 09.11 | Complementary Unbound/Reimagined + Sildur's held-item render; Unbound hand NaN reproduced; Reimagined/Sildur's hand finite |

Do not treat the checkpoint as "all packs work". It proves the pipeline starts and the three tested
packs render; it says nothing about the other 12 directories.

---

## Done — implemented and statically verified in this tree (2026-11-10)

| ID | What | Evidence |
| --- | --- | --- |
| D-01 | `#include` graph, recursive resolution, JCPP preprocessor, `#version` hoisting | `ShaderPack.java:128-143,212-228`; `shaderpack/include/*`; `JcppProcessor`, `GlslCollectingListener` |
| D-02 | `DRAWBUFFERS` digit-strings incl. concatenated `146`/`189`; `RENDERTARGETS` comma decimals; **last** occurrence wins | `ProgramDirectives.java:48-60,116-131`; `CommentDirectiveParser.java:31-32`; Aurora statically checked |
| D-03 | Program arrays 0..98 (`prepare`, `deferred`, `composite`, `shadowcomp`) | `ProgramSet.java:178-190` |
| D-04 | Compute arrays `<name>`, `<name>_a`…`<name>_z` | `ProgramSet.java:192-209` |
| D-05 | Fallback map: Hand→TexturedLit→Textured, Terrain→TexturedLit, EntitiesTrans/Glowing exist | `ProgramId.java`; Sildur's hand fallback already confirmed in logs |
| D-06 | `colortex<n>MipmapEnabled` + legacy buffer names | `ProgramDirectives.java:80-105` |
| D-07 | `size.buffer.<buffer>=<x> <y>` (float = relative, int = absolute) | `ShaderProperties.java:152-161`; `TextureScaleOverride`; `PackDirectives.java:235-259` |
| D-08 | `scale.<pass>` viewport scale | `ShaderProperties.java:139-150` |
| D-09 | `flip.<pass>.<buffer>` | `ShaderProperties.java:283-288` |
| D-10 | `program.<dim>/<id>.enabled=<expr>` incl. `&&`, `\|\|`, `!` | `ShaderProperties.java:257-259`; `ShaderPack.java:184-196` (`iris$evaluateCondition`) |
| D-11 | `texture.<stage>.<sampler>` for PNG / `ns:path` / `minecraft:dynamic/lightmap_1` | `ShaderProperties.java:261-281`; `CustomTextureManager` |
| D-12 | Stage toggles: `particles.before.deferred`, `prepareBeforeShadow`, `separateAo`, `oldLighting`, `sun/moon/clouds/vignette`, `blend.*`, `alphaTest.*` | `ShaderProperties.java:98-134,163-256` |
| D-13 | Feature flags: exactly 5 (`SEPARATE_HARDWARE_SAMPLERS`, `PER_BUFFER_BLENDING`, `COMPUTE_SHADERS`, `ENTITY_TRANSLUCENT`, `UNKNOWN`); unknown **required** → pack refused with error screen | `FeatureFlags.java:11-16`; matched the 1.16.5 tree when it still existed (2026-11-10) |
| D-14 | Colortex formats incl. `RGB16_SNORM`, `RGBA32UI`, `RGB10_A2`, `R11F_G11F_B10F`; unsupported → warn+ignore | `InternalTextureFormat.java:35,76,80,81` |
| D-15 | Compute execution in prepare / deferred / composite arrays | `CompositeRenderer.java:75-87,199-205,301-336` |
| D-16 | Image binding path (auto-detected image uniforms, render-target images, `layered=false` fix) | `ProgramImages`, `ImageBinding`, `samplers/IrisImages` |
| D-17 | `shadow.csh` compute dispatch before shadow pass | `DeferredWorldRenderingPipeline.java:292,926-930` |
| D-18 | Pack list sorting ignores `§` chat-formatting prefix | `ShaderpackDirectoryManager.java:83` |

---

## In progress

| ID | What | State | Next |
| --- | --- | --- | --- |
| P-01 | Unbound `gbuffers_hand` RGB becomes NaN inside its own shading path; final composite samples the alt buffer and shows black | `unverified` fix; root cause localised; `[HAND-PRE]`/`[HAND]`/`[HANDUNI]`/`[HANDFINAL]` probes added, not yet deployed | build → deploy → user run → `log-probe`; if uniforms finite, diff patched `gbuffers_hand` per pack |
| P-02 | 16-pack static audit | analysis complete, this file is the consolidation | delete `docs/tmp_shader_audit.*` after the backlog below is accepted |

---

## Backlog — ordered smallest/simplest first

Size: **S** ≤ 1 file / low risk · **M** = parser + one renderer path · **L** = new GL subsystem.

| ID | Size | Packs affected | Symptom without it | Task | Acceptance |
| --- | --- | --- | --- | --- | --- |
| B-01 | S | none today | `RENDERTARGETS` with `" 1"` tokens would throw `NumberFormatException` | `parseDigitList`: `trim()` each token; filter empty | unit-style check; no pack changes |
| B-02 | S | none today | `DRAWBUFFERS` with spaces yields buffer `-1` | `parseDigits`: ignore non-digits after trim, log once if empty | same |
| B-03 | S | Complementary (VERYHIGH/ULTRA), Photon, Bliss | coloured-lighting floodfill never runs (`shadowcomp.csh` parsed, never dispatched); `getShadowCompCompute()` has **no call site** | dispatch `getShadowCompCompute()` before shadow pass, same place as `shadowComputes` | `[SHADOWCOMP]` log: N programs dispatched when `COLORED_LIGHTING>0`; no GL 1286 |
| B-04 | M | Complementary, Noble, Bliss | `image.<name> = ...` directives in `shaders.properties` are not parsed at all; `voxel_img`/`floodfill_img*` never created/bound | parse `image.*` (name + 9-token spec) into custom image data; create textures; bind by uniform name in compute programs | Unbound ULTRA: images created at declared sizes/formats, `glGetError()==0` |
| B-05 | M | Mellow, Sundial, Photon | raw `TEXTURE_1D/2D/3D` `.bin` custom textures rejected (`ShaderProperties` multi-part value rejected; `ShaderPack.readTexture` TODO; `CustomTextureData.RawData*` never instantiated) | implement raw texture specs + upload path | Mellow `gaux3` worley 64³ R8 loads; Sundial RGB16 2D loads; no "more parts" warning |
| B-06 | M | Bliss, Noble, Photon | `gbuffers_block_translucent` (and `gbuffers_particles*` in Photon) has no `ProgramId`, so translucent blocks/particles fall back to another gbuffer program | add modern program IDs + route 1.12.2 translucent block/particle draws to them | Bliss `TRANSLUCENT_ENTITIES` path renders; program listed in startup dump |
| B-07 | L | Noble, Reverie, Bliss | SSBO blocks not implemented; Noble/Reverie voxel paths cannot work | implement shader storage buffers (creation, binding by block name, `glBufferSubData` for known uniforms) | Noble/Bliss load and voxel path runs without missing-buffer errors |
| B-08 | L | Noble, Photon | 16-bit storage / subgroup extensions not declared or advertised | add `#extension` support check + `GL_NV_gpu_shader5`/`GL_KHR_shader_subgroup_*` capability advertising | extension-dependent shaders compile on a capable driver |
| B-09 | S (after B-04/B-07) | Reverie | **pack refused at load**: required `SSBO CUSTOM_IMAGES SEPARATE_HARDWARE_SAMPLERS HIGHER_SHADOWCOLOR`; last two are unknown → `FeatureMissingErrorScreen` | extend `FeatureFlags` to modern-Iris set, but only mark a flag supported when the underlying feature exists (SSBO → B-07, CUSTOM_IMAGES → B-04, HIGHER_SHADOWCOLOR → shadowcolor16f) | Reverie loads; no error screen on default hardware |
| B-10 | M | Complementary (VERYHIGH/ULTRA), Bliss | `image3D` / custom image uniforms are absent even though `ProgramImages` exists; shadowcomp compute expects them | part of B-04 + B-03; verify `image3D` binding (not only render-target 2D) | floodfill produces non-zero output; no 1286 |

---

## Out of scope for 1.12.2 (no equivalent subsystem)

| Item | Why |
| --- | --- |
| `dh_terrain` / `dh_water` (Distant Horizons) | DH does not exist on 1.12.2; programs are absent from `ProgramId` and are ignored |
| `voxy_*` programs | Voxy is not a 1.12.2 mod |
| `setup` program stage | not present in Oculus 1.16.5 either; modern-only |
| `begin`/`end` program stages | not present in Oculus 1.16.5; Mellow's `begin.csh` is a modern-only compute stage |
| `gbuffers_particles_translucent` | only if a pack ships it; Photon ships `gbuffers_particles` — covered by B-06 |

---

## Per-pack prediction from the static audit (no launch needed)

| Pack | Expected now | Blocking cards |
| --- | --- | --- |
| Complementary Unbound r5.2.2 | loads; default profiles render; **hand NaN** P-01; colour-lighting compute never runs | P-01, B-03, B-04 |
| Complementary Reimagined r5.5.1 | loads; hand finite (control); same shadowcomp gap at high profiles | B-03, B-04 |
| BSL v8.4.01 | loads; expected mostly correct (lineage matches port); `program.enabled` expressions implemented | none known |
| Pastel v1.200 | same lineage as BSL; expected mostly correct | none known |
| Sildur's Enhanced Default | loads; only `gbuffers_textured` + sky/clouds; hand uses fallback (verified in logs) | none known |
| Sildur's Vibrant Extreme | loads; no entities/hand programs; formats supported | none known |
| Sildur's Fabulous (folder) | **resource pack, not a shader pack** — ignore | — |
| §lE-LITE 5.1.3 | loads (sorting strips `§`); risk: `GL_EXT_gpu_shader4`/`GL_ARB_gpu_shader5`, `RGB10_A2`, `R8` | B-08 (verify) |
| superDuperVanilla | loads; `RGB16_SNORM` supported; 40 `RENDERTARGETS` files | none known |
| Aurora Fantasy 5.6 | loads; `DRAWBUFFERS:146/189` parsed; `texture.deferred.colortex*` supported; `particles.before.deferred` implemented | none known |
| Bliss v2.1.2 | loads (all flags optional); **partial**: `gbuffers_block_translucent` ignored, shadowcomp compute ignored, SSBO path absent, images partial | B-03, B-04, B-06, B-07 |
| Noble v1.9.9 | loads; **broken voxel/coloured-light path** (SSBO + `RGBA32UI` + 16-bit storage + compute) | B-07, B-08 |
| Reverie v1.0 | **refused at load** (unknown required flags) | B-09 (needs B-04/B-07 first) |
| Photon v1.4 | loads; **partial**: `setup.csh` ignored (modern-only), shadowcomp ignored, raw 3D textures unsupported, `gbuffers_particles` ignored | B-03, B-05, B-06 |
| Mellow v3.5 | loads; `size.buffer.*` and `program.*.enabled` work; `gaux3` `.bin` cube and custom LUT stage partially missing | B-05 |
| Sundial Lite v1.2.0 | loads; `clrwl_*` compute names ignored; `RGB16` `.bin` custom texture missing | B-05 (and compute-name mapping, unsized) |

---

## Next three cards to execute (smallest first)

1. **B-01 / B-02** — defensive directive parsing (S, no pack regression risk).
2. **B-03** — wire `shadowcomp.csh` dispatch (S, unlocks Complementary coloured lighting; requires B-04 for images to actually feed it).
3. **B-04** — `image.*` directive parsing + custom image creation/binding (M, unblocks B-03, B-09, B-10).

B-05 (raw textures) is the next independent M; do it in parallel only if the B-04 slice is blocked on
in-client verification.
