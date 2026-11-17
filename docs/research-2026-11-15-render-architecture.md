# Research 2026-11-15 — modern render architectures (Iris / Sodium / Nvidium / Meshelium / Canvas)

Status: desk research, no in-client verification. Items are `unverified` web/source findings unless a
file:line from a local tree is given. Sources: local reference trees (`I:\MINECRAFT_MODS\Iris` 26.x,
`I:\MINECRAFT_MODS\Oculus` 1.20.1, `I:\MINECRAFT_MODS\sodium` current, `I:\MINECRAFT_MODS\Relictium`,
`I:\MINECRAFT_MODS\embeddium`), Meshelium `TECHNICAL.md` (fetched 2026-11-15), Modrinth/GitHub pages,
DDG HTML search. `websearch` (Tavily) was 403 all session; direct `webfetch` worked.

---

## 1. What changed in the Minecraft 1.17+ render API (and why our port is structurally different)

1.17 replaced the fixed-function pipeline with **vanilla core shaders**:

- Every draw runs through a `ShaderInstance` (`rendertype_solid`, `rendertype_cutout_mipped`, …)
  driven by `RenderSystem`; vertex layouts are `VertexFormat`s whose elements have **fixed names**
  (`Position`, `Color`, `UV0` (atlas), `UV1` (lightmap), `UV2` (overlay), `Normal`) and vanilla's
  core shaders bind them by name. `RenderType` composites state (shader, texture, blend, depth,
  cull) and the game sorts draws by type.
- There is no matrix stack, no `glBegin`, no `TexEnvi`: all state is shader uniforms + `RenderSystem`
  state machine. Matrix data flows through uniform buffers (`PosTex`-style `VertexFormat`s +
  std140 UBOs).
- No more `gl_ModelViewProjectionMatrix` in shaders — core profile semantics in vanilla shaders.
  This is exactly why a **core-profile context cannot run our shader packs** (all packs are
  `#version … compatibility`).

Iris in that world (`IrisShaders/Iris`, 26.x, local tree):

- **Extends vanilla shaders instead of replacing them.** `gl/shader/ExtendedShader`,
  `ShaderAccess`, `ShaderSupplier`, `ShaderOverrides`, `SodiumShader`, `pathways/` packages:
  Iris patches *vanilla's own* `ShaderInstance` sources so vanilla’s render pipeline keeps working
  and Iris only swaps programs (`ShaderMap`, `ShaderKey`, `ShaderLoadingMap`).
- **Lazily compiled programs keyed on `ShaderKey`** (`pipeline/programs/ShaderLoadingMap`:
  `ShaderSupplier[] shaders = new ShaderSupplier[ids.length]` — supplier per key, compile on first
  use), not "build every program at pack load" as our 1.16.5-era `ProgramSet` does.
- **Phase machine**: `pipeline/WorldRenderingPhase` + `IrisRenderingPipeline.setPhase/getPhase` with
  `shouldRemovePhase` deferral and GL debug groups per phase — one pipeline object owns the whole
  frame instead of the 1.16.5 patchwork of `beginPass` hooks.
- **One GLSL transformer tree per pipeline stage** (`pipeline/transform/…`): `SodiumTransformer`,
  `VanillaTransformer`, `CompositeTransformer`, `EntityPatcher`, `LayoutTransformer` … with
  parameters objects (`SodiumParameters`, `VanillaParameters`, `DHParameters`). Notably
  `LayoutTransformer` exists there — upstream handles `layout(location=)` explicitly during patching.
- Compute (`ComputeParameters`, `ColorSpaceComputeConverter`), SSBO features (`FeatureFlags.SSBO`,
  `SamplerLimits.maxShaderStorageUnits`), 8 shadow color buffers (`HIGHER_SHADOWCOLOR`) — the same
  deltas our kanban B-07/B-09 track.

**Our port (1.12.2)** inherits the 1.16.5 fork structure: all programs built upfront by `ProgramSet`,
pipeline as a patchwork of mixins around vanilla fixed-function (`DeferredWorldRenderingPipeline`),
no `ShaderKey` laziness. The 1.17+ API is unreachable on 1.12.2 — but the *organizational* ideas
(phase machine, lazy keyed programs, per-stage transformers with a layout transformer) are portable.

## 2. Modern Sodium (local tree, `net.caffeinemc.mods.sodium.client.render.chunk`)

Measured differences vs Relictium (our renderer, Sodium 0.1-lineage):

| Area | Modern Sodium | Relictium (our port) |
| --- | --- | --- |
| Vertex format | `CompactChunkVertex`, **STRIDE = 20 bytes**, 20-bit position, 15-bit UV | `XHFPModelVertexType`, **STRIDE = 44 bytes**, 16-bit pos + floats for midTexCoord |
| Per-chunk offset | **UBO**: `UniformBufferManager` — global std140 uniform buffer (256 B) + per-region buffers (`GpuBufferSlice`, `DynamicGpuDataStorage`), bound once | **generic vertex attribute 4 set per draw** (`glVertexAttrib4f(MODEL_OFFSET, …)`); the very mechanism that broke BSL's shadow map (slot collision, see kanban A-01) |
| Visibility | 64-bit long per section encoding 8×8 face-to-face visibility (`VisibilityEncoding.encode(VisibilitySet)`), BFS in `OcclusionCuller`/`SectionTree`, **async** (`CullTask`), `RemovableMultiForest` renderable set, out-of-graph fallback | `ChunkGraphCuller`/`ChunkGraphNode` with `lastVisibleFrame` equality marking, **synchronous** |
| Translucency | **BSP tree** dynamic sort (`BSPWorkspace`, `Inner{Binary,Multi,FixedDouble}PartitionBSPNode`, `DynamicTopoData`, `TopoGraphSorting`), static/dynamic sorter split, `SharedIndexSorter` + `SharedQuadIndexBuffer` (sort by re-ordering indices, not by rewriting vertices) | per-quad vertex sort on rebuild + camera-distance chunk sort |
| Build scheduling | job budgets (`LimitedResourceBudget`, `UploadResourceBudget`), duration estimators (`JobDurationEstimator`, `ExpDecayLinear2DEstimator`), deferred task list | simple rebuild queue |
| Regions | `RenderRegion`/`RenderRegionManager` | region arena in the multidraw backend (similar concept, coarser) |

## 3. Third-party renderers — Nvidium / Meshelium (GPU-driven mesh shaders)

Nvidium (MCRcortex, LGPL, NVIDIA-only): replaces Sodium’s draw path with `GL_NV_mesh_shader` +
5 other NVIDIA extensions + `GL_ARB_sparse_buffer` (80 GB sparse virtual arena), GPU-side culling of
terrain, disables itself while Iris renders.

**Meshelium** (`ded811/Meshelium`, MC 26.2/26.3, Vulkan, `docs/TECHNICAL.md` — fetched, this is the
best-written design record of the set). Cross-vendor (`VK_EXT_mesh_shader`, one extension) and rides
**vanilla’s own** Vulkan device/allocator/queues. Design points worth stealing:

- **16-byte packed vertex** (vanilla is 28); cameras-relative 32-bit float rendering; a known
  sub-block precision trade at extreme distance, accepted deliberately and documented.
- **One CPU-recorded dispatch per frustum-visible region with push constants** — no GPU-written
  indirect command buffers at all. Vulkan mesh-task indirect has no `firstTask` field, so the
  author *removed* the problem rather than solving it: “the problem was removed, not answered”.
- **Two-phase occlusion**: A draws last-frame-visible geometry to prime depth, box-rasterizes region
  and section AABBs with colour writes off to stamp visibility, B re-draws newly visible geometry in
  the **same** frame (no pop on camera cuts). Vanilla flood-fill kept as correctness fallback.
- **Ping-pong frame-stamp visibility** (two uint buffers by frame parity; every writer in a frame
  writes the identical value via atomic exchange) — replaces Nvidium’s same-address cross-stage race
  (UB under the Vulkan memory model). No clearing pass ever; stale stamps can add a draw but never
  suppress one.
- **Coverage guard — “everything or nothing”**: four drop counters; if **any** moves once, the mod
  stops cancelling vanilla’s draws for the whole world and goes passive. Monotonic, read once per
  frame, re-arms only on clean world load. Never a partial world, never eviction.
- **No eviction** under VRAM pressure (vs Nvidium’s eviction heuristic) — 256 MiB elastic arena that
  grows by copy-and-swap at identical offsets, destroyed after a **fenced F+3 lag** derived from
  vanilla’s own submit timeline (two submits in flight ⇒ frame F+3 provably complete).
- **Measured, not assumed** workgroup shape: 32 quads/mesh WG, 32 sections/task WG — swept on
  hardware; RDNA4’s advertised preferred 256 invocations was a measurable regression when approached.
- **Greedy meshing** with a strictly-affine merge predicate (same facing/plane/material/sprite/
  orientation + affine corner field), off by default: **5.9 %** fewer quads with smooth lighting on,
  **18.0 %** with it off; ~0.23 ms/frame saved at 64 chunks/1440p. Merged quads carry a tile-repeat
  count packed into 5 spare bits and sample with `textureGrad` on the **unwrapped** coordinate so the
  gradient does not spike at tile seams (visible as a mip grid at distance otherwise).
- **“A renderer whose bugs live in transitions cannot be tested only in steady states”** — a rebuild
  handover hole (old released before new resident for ≥1 frame) was invisible for three versions on
  land and only surfaced over an ocean as a black chunk. Their regression leg now forces *block*
  edits, not `allChanged()`.
- **120-chunk render distance ceiling**, not 128: the client’s view distance travels as a signed byte
  in `ClientInformation`, so 128 arrives as −128 and clamps to 2. A wire-format limit, not taste.
- **MC 26.2 Vulkan uses reversed Z** (clear 0.0, GEQUAL), discovered via disassembly recon — every
  Meshelium pipeline including the occlusion box rasters inherits it.

## 4. Canvas (grondag, vram-guild/canvas)

Third major shader implementation (own pack format, FREX API). Not fetched in detail this session
(DeepWiki 429); from the repo description: shader system owns GLSL preprocessing with
Canvas-specific extensions, program management, **material state encoding** (packs material into
vertex/instance data rather than uniforms) and uniform provisioning. Worth a separate read if we ever
revisit material encoding; the port’s `mc_Entity` packing problems (kanban A-02) are a poor cousin of
that design.

## 5. Web reading list (GPU-driven rendering / MDI)

- `cpp-rendering.io/indirect-rendering/` — “A way to a million draw calls”, GPU-side culling with
  indirect draws.
- `ktstephano.github.io/rendering/opengl/mdi` — OpenGL MDI, multi-threaded command-buffer writing,
  `GL_DRAW_INDIRECT_BUFFER` as SSBO-usable GPU memory.
- `salivity.github.io/opengl/article/multi-draw-indirect-rendering-in-open-gl` — MDI + scene graphs.
- `vkguide.dev/docs/gpudriven/gpu_driven_engines/` — GPU-driven rendering overview (compute-built
  draw lists); `docs.vulkan.org` MDI sample (best practices: max draw count, alignment).
- YouTube: “How Minecraft Shaders Actually Work”, “How Shaders Work (in OpenGL) — How to Code
  Minecraft Ep. 3”, mshah’s OpenGL pipeline series (pipeline deep dives). Quality varies; the
  Meshelium TECHNICAL.md is strictly better engineering reading than any of these.

## 6. Applicable to our 1.12.2 port, ranked by (value × feasibility)

1. **UBO for per-chunk/per-region offsets instead of `glVertexAttrib4f(4,…)` per draw**
   (`UniformBufferManager` pattern). GL 3.1 UBOs are available on our 4.6-compat context. This
   *removes the fragile slot-4 contract* that broke BSL (kanban A-01’s root cause), removes a
   per-draw generic-attribute update, and matches where every modern renderer put this data.
   Feasible: needs `GlBuffer`-style std140 buffer + layout binding in the patched chunk shaders
   (`uniform` block instead of `attribute vec4 iris_ModelOffset;` in `SodiumTerrainTransformer`).
2. **Two-phase occlusion in the shadow pass** (kanban B-OCCLUSION / the existing TODO at
   `ShadowRenderer:1241`). Phase A = last-frame visible geometry primes depth; box-raster stamp;
   phase B = redraw newly visible same frame. Even CPU-side face-visibility longs (modern Sodium’s
   64-bit `VisibilityEncoding`) instead of our `renderChunksMany=false` would cut the shadow pass
   from O-all-chunks-in-radius toward O-visible.
3. **Index-based translucency sort** (`SharedIndexSorter` idea): sort by re-ordering indices over a
   shared vertex buffer instead of rebuilding geometry — Relictium currently re-sorts quads by
   rewriting vertices.
4. **Coverage-guard philosophy** for any future “risky” renderer path: everything-or-nothing with a
   monotonic latch beats eviction/heuristics for player-visible reliability.
5. **Lazy `ShaderKey`-style program compilation** (Iris 26.x `ShaderLoadingMap`) — turns pack load
   from “compile 100 programs up front” into “compile what the frame actually uses”. Big ergonomics
   win, moderate refactor of `ProgramSet`.
6. **Compact vertex format** 44 → ~20-28 bytes (20-bit position + 15-bit UV + packed material, as in
   modern Sodium / Meshelium). Highest payoff for bandwidth but touches every writer, the format
   table (kanban A-01) and `mc_Entity` packing — treat as a 2.0-format change, not a fix.
7. **Not applicable**: mesh shaders/Vulkan (GL 4.6 compat + LWJGL 2.9.4, packs are compat GLSL,
   1.12.2 has no Vulkan backend), reversed Z (would require rewriting depth handling in every pass),
   sparse buffers (driver-dependent, disabled even by Nvidium on Linux).

The single most valuable sentence from the whole reading, for our project: *Meshelium either draws
everything or draws nothing — it never draws a partial world.* Our failure modes today are exactly
the opposite (one broken attribute → a subtly broken shadow map, discovered only by a probe).
