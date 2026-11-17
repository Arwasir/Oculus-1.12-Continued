# TODO — Oculus 1.12.2 performance overhaul ("render fast on ordinary machines")

**Status: NOT STARTED. RESEARCH-ONLY DOCUMENT.** Execute only after **all** compatibility work is
closed and the user explicitly authorizes it. Prerequisites (from `docs/kanban.md`): A-01, A-02,
B-01…B-11, R-01…R-04, V-01/V-02, P-01…P-03 resolved and `verified` in-client, and the probe cleanup
list (section 3) emptied. This plan changes values every pack can see — it must not be interleaved
with compatibility debugging.

Goal (user, 2026-11-15): the whole renderer must run very fast on **ordinary CPUs**, memory footprint
must shrink, draw calls must shrink; GPU acceleration should be used **when possible and exposed as
a setting**, not assumed. Working hypothesis: Minecraft does not *require* heavy GPU work — it
requires a disciplined CPU side and a cheap, batched GPU side.

Everything below that is not measured is marked `expected`, never `verified`.

---

## 1. Measurement rules (apply before *and* after every card)

1. **No change without a harness.** Build first, optimize second. The harness (card P-1) is the
   first deliverable, and every later card quotes its before/after numbers in this file.
2. **CPU and GPU numbers are never summed** (stolen verbatim from Meshelium’s PERFORMANCE.md
   method): whole-frame wall time on the render thread, plus per-pass GPU timestamps, reported
   separately.
3. **Two hardware legs:** a low-end leg (integrated GPU / 2-core CPU — the whole point of this plan)
   and a reference leg. A change that only helps the reference leg is not accepted.
4. **Regression latch, not heuristics:** if any measured layer regresses beyond a stated threshold,
   the change is reverted, not “tuned”. Meshelium’s coverage-guard philosophy applies to optimization
   too: *either the whole card wins, or it does not ship*.

Metrics to capture per frame: render-thread wall time (µs), tick time, GL draw-call count, GL
state-query count (`glGet*`), CPU allocations on the render thread (bytes + count), committed direct
buffers, VRAM estimate, GPU pass time via timestamp queries, chunk-rebuild queue depth.

---

## 2. Where we actually stand (measured 2026-11-15, `wc`/grep of the working trees)

| Item | Number |
| --- | --- |
| Oculus port | 712 `.java` files, **180 974 lines** |
| Relictium (renderer) | 380 files, **176 189 lines** |
| `TEMPORARY` debug probes | **100 markers in 24 files** (Oculus) + 6 in 4 files (Relictium) |
| Mixins | 121 files, 39 with explicit `targets=` (several target vendored stub classes and are dead — see AGENTS.md) |
| Vendored JOML | 71 files, **128 603 lines** (a full math library copy; huge line count, but the live question is which entry points are *actually reached*, not the line count) |
| Chunk vertex | **44 bytes** (`XHFPModelVertexType.STRIDE`) vs modern Sodium’s **20** and Meshelium’s **16** |
| Per-chunk offset mechanism | `glVertexAttrib4f(MODEL_OFFSET=4, …)` once per draw (generic attribute, no VAO array) vs modern Sodium’s **std140 UBO** bound once per frame |
| Engine GL wrapper | `IrisRenderSystem`: every “DSA” call is bind-then-operate, no restore (AGENTS.md) — constant factor on *every* texture/FBO operation |
| Custom uniforms | `changed` is forced `true` every frame (`CachedUniform.update`, inherited upstream TODO) → `pushIfChanged` degrades to unconditional push: **O(programs × uniforms)** GL calls per frame |
| Attribute contract | two conventions (chunk path 0..9, vanilla path 11..14), merged into one by A-01 — the cleanup must be final before this plan starts |

---

## 3. Workstreams

Size: **S** ≤ a few files, local · **M** = cross-subsystem · **L** = new pipeline core · **X** = research.

### P-0 — Cleanup (S, mechanical, do first)
- **P-0.1 Remove every TEMPORARY probe.** 100 markers / 24 files. List is maintained in the cleanup
  section of `docs/agent-handoff.md`; includes `[ATLAS BIND]`, `[SHADOWGRID]` (which does a full-map
  `readPixels` + 25 world raycasts every 5 s), `[SHADOWPNG]`, `[SHADOWMAT/MVP/MAP]`, `[MATID]`,
  `[ATTRIB LOC]`, the `[HAND*]` family. Each removal = PR by itself. `expected`: removes periodic
  4 MiB readback stalls and ~50 `glGet*` calls per probe tick. Risk: 0 after compatibility is green
  (they exist only because of open defects).
- **P-0.2 Dead-mixin audit.** Mixins targeting vendored stubs are dead (AGENTS.md). Enumerate by
  “mixin target class exists in the dev/deobf runtime classpath”; remove those that can never fire.
  Risk: medium — requires the stub-existence check, not opinion.
- **P-0.3 GL wrapper consolidation.** One GL access layer (either `IrisRenderSystem` or
  `GlStateManager`-based), no duplicated bind/operate paths. `expected`: removes the bind-then-leave
  divergence that makes state bugs “look impossible” (AGENTS.md), and shrinks per-op cost.
- **P-0.4 Vendored JOML usage audit.** Not “delete the library” — *measure which entry points are
  live*, document the rest as dead surface. Removal only if the live set is genuinely small.
- **P-0.5 Finish the attribute single-source-of-truth table** (kanban A-01/D-section): one
  declarative table drives binds, VAO pointers and the post-link audit. No second convention.

### P-1 — Measurement harness (S/M, prerequisite)
A debug screen + log emitter with the section-1 metrics, plus a fixed-walk benchmark world
(deterministic seed, scripted camera, 60 s capture). Save runs to `bench/*.json` so before/after is
a diff, not a memory.

### P-2 — Vertex format compaction + UBO offsets (M, the big memory/draw win)
- 44 → target ≤ 28 bytes. Concrete: `midTexCoord` 2 floats → 2 normalized unsigned shorts (modern
  Sodium does exactly this and documents the denormalization caveat); `tangent`/`normal` packed;
  keep `mc_Entity` 2 shorts + `at_midBlock` 4 bytes (contract from kanban A-02/B-11).
- **Offset into a std140 UBO**, one per region set, bound once per frame — replaces the per-draw
  `glVertexAttrib4f` and *removes the slot-4 contract* (the root cause of the BSL shadow defect).
  Sources: modern Sodium `UniformBufferManager` (local tree, `GpuBufferSlice` + `DynamicGpuDataStorage`,
  global 256 B buffer + per-region buffers), Iris 26.x. GL 3.1 UBOs are available on our 4.6-compat
  context; LWJGL 2.9.4 exposes `glUniformBlockBinding`/`glBindBufferBase`.
- `expected`: ~40 % less mesh VRAM and vertex bandwidth; fewer per-draw CPU operations; removes a
  whole class of attribute-slot contract bugs. Risk: touches every writer, both backends, the shader
  transformer — but A-01/B-11 leave exactly one table to change.
- 16-bit quantization is not a guess: arXiv:2505.18764 evaluates render-target formats
  systematically and finds float16/unorm16 the accuracy-efficiency optimum (float32 is *slower*),
  and Schütz 2022 shows adaptive per-batch precision cutting most vertex loads to 4 bytes.
- Meshelium’s documented precision trade (quantized camera-relative positions visible only under
  zoom) is the bar to *not* cross: we keep enough bits, and document the trade we accept.

### P-3 — Uniform system: stop pushing unchanged values (M)
Fix `CachedUniform.changed` with the per-pass notifier reset that upstream already uses for samplers
(`ProgramSamplers.notifiersToReset` in the local Oculus reference; `ProgramUniforms` carries the same
field). `expected`: custom uniforms become O(changed) GL calls instead of O(programs × uniforms).
Low risk, mechanical, and it is *also* an inherited upstream bug, so the fix is reference-backed.

### P-4 — Visibility and culling (M/L, CPU-side win)
- **Face-visibility as a 64-bit long per section** (8×8 direction bitfield) replacing the
  `lastVisibleFrame`-equality marking, and an **async cull task** so the camera-frame walk is not on
  the render thread. Source: modern Sodium `VisibilityEncoding`, `OcclusionCuller`, `CullTask`,
  `RemovableMultiForest` (all in the local tree).
- **Shadow pass occlusion** (kanban TODO at `ShadowRenderer:1241`): two-phase pattern from Meshelium —
  draw last-frame-visible to prime depth, box-rasterize section AABBs with color writes off, re-draw
  newly visible *in the same frame*; vanilla flood-fill stays the correctness fallback. On GL we do
  this with a depth-only prepass, not mesh-task shaders.
- Only if hardware occlusion queries ever enter the picture: **CHC++** (Mattausch, Bittner, Wimmer,
  *Computer Graphics Forum / Eurographics 2008*; predecessor CHC: Bittner et al. 2004, TU Wien PDF)
  is the reference for query batching with temporal coherence.
- `expected`: shadow pass cost moves from O(all sections in radius) toward O(visible);
  camera-dependent cull artifacts stop being a correctness lever.

### P-5 — Draw calls and state (M)
- **Translucency sort by index re-ordering** over a shared index buffer instead of rewriting
  vertices (modern Sodium `SharedIndexSorter` / `SharedQuadIndexBuffer`). If exact order becomes the
  goal rather than a good-enough sort, LucidRaster (arXiv:2405.13364) is the published GPU software
  rasterizer for exact OIT at ~3× the cost of hardware blending.
- **Kill per-frame `glGet*` state queries** in hot paths (they force sync points); replace with a
  tracked-state mirror in the wrapper built in P-0.3.
- Audit the bundled `batchedentityrendering` package: it exists in-tree; measure whether its sort
  is actually effective under shaderpacks and whether entity draw count can fall further.
- Region multidraw already exists; measure `glMultiDrawElementsIndirect` command-record cost vs a
  GPU-computed command buffer — see P-8.

### P-6 — CPU-side discipline (M, the user’s core thesis)
- **Zero-allocation render frame**: profile the render thread with allocation counters; eliminate
  per-frame `List`/`Map`/`String`/iterator-boxing in hot loops by pooling and pre-sized arrays.
  Data-oriented layout for the hot tables (SOA over AOS where it matters — cache-line thinking, the
  Muratori/Frykholm school, see section 6).
- **No work the frame does not need**: `shouldUpdate`-style guards with timestamps (the port already
  has one good precedent — “cloud regeneration took 10 % of frame time before we applied this fix”,
  `ShadowRenderer:1256-1261`); extend the same idea to shadow map rebuild cadence (sun moves slowly)
  and to uniform recomputation.
- **Chunk rebuild budgets** with duration estimators so the build threads never starve the render
  thread (modern Sodium: `JobDurationEstimator`, `LimitedResourceBudget`).

### P-7 — Memory and lifetimes (M)
- Direct-buffer and texture lifetime audit; Meshelium-style **idle memory trim** (return unused
  arena headroom after a settle window, “measures staged volume rather than perfect silence”
  because a live server ticks forever).
- VRAM math that *knows* the device: derive ceilings from the largest device-local heap, not a
  constant (Meshelium’s “largest single heap, not the sum” lesson — discrete cards report a small
  resizable-BAR heap as a second device-local heap).
- Heap/GC: one young-generation pause per frame on a low-end machine is a visible hitch; the
  harness must count GC events, not just averages.

### P-8 — Research track (X, nothing promised, everything measured before adoption)

**2020+ arXiv / cs.GR frontier (searched 2026-11-15, all IDs verified):**

- **Aokana: A GPU-Driven Voxel Rendering Framework for Open World Games** — arXiv:2505.02017
  (2025, doi 10.1145/3728299). The closest thing in the literature to our problem: open-world voxel
  game, SVDAG (Sparse Voxel Directed Acyclic Graph) + LOD + streaming, GPU-driven pipeline, “tens of
  billions of voxels”, **9× memory reduction, up to 4.8× faster** than previous SOTA, and explicitly
  designed to drop into existing engines alongside mesh rendering. **Verdict: the reference paper for
  any far-future “voxel-native” path; not a drop-in for a shaderpack-compatible OpenGL renderer.**
- **Schütz, Kerbl, Wimmer — Software Rasterization of 2 Billion Points in Real Time** —
  arXiv:2204.01287 (2022). Batch-level frustum cull + LOD + *adaptive coordinate precision chosen per
  batch inside a compute workgroup*; with visibility buffers most points load only **4 bytes**.
  **Verdict: the “bytes per vertex” discipline is directly portable to our P-2 compaction; the
  compute-raster path itself is R&D.**
- **CuRast (Schütz et al., arXiv:2604.21749, 2026)** — 3-stage software rasterizer, small triangles
  rasterized directly with `atomicMin` depth, 2–5× (unique) and up to 12× (instanced) faster than
  Vulkan — **but Vulkan stays an order of magnitude faster for low-poly meshes, and transparency is
  unsupported.** Verdict, honest and important: *Minecraft terrain is exactly the low-poly,
  transparency-heavy case where compute rasterization loses.* Read this one as the contra-indication
  for the fashion, not the recommendation.
- **LucidRaster: GPU Software Rasterizer for Exact Order-Independent Transparency** —
  arXiv:2405.13364 (2024). Two-stage sort + sample accumulation; “on average faster than high-quality
  OIT approximations and only ~3× slower than hardware alpha blending”. **Verdict: candidate for the
  P-5 translucency card** — a published alternative to our index-resort approach if quality (exact
  order) becomes the goal.
- **StopThePop (Radl et al., SIGGRAPH 2024 / TOG 43(4), arXiv:2402.00525)** — hierarchical
  rasterization that resorts and culls per level with minimal overhead; accepting a 4 % slowdown
  halved the primitive count and ended up **1.6× faster with 50 % less memory**. Verdict: the exact
  trade shape we want from our culling cards — *pay a little, remove half the work*.
- **Efficient Differentiable Hardware Rasterization for 3DGS** — arXiv:2505.18764 (2025). Systematic
  format evaluation concludes **16-bit render targets (float16 / unorm16) are the accuracy-efficiency
  sweet spot**, float32 targets are *slower* in the forward pass due to suboptimal hardware paths.
  Verdict: published backing for the 16-bit/norm-quant choices in P-2’s vertex compaction.
- **NVGS: Neural Visibility for Occlusion Culling** — arXiv:2511.19202 (2025). Learned
  viewpoint-dependent visibility + instanced software rasterizer. Verdict: frontier only, not for a
  1.12.2 mod; listed so the occlusion-culling state of the art is on record.
- **TemporalGS (arXiv:2607.03390)** — temporal-prior selective rendering of only the tiles the
  previous frame cannot approximate. Verdict: the same idea our P-6 “no work the frame does not
  need” uses; a paper-backed name for it.
- **Strand hair software rasterization (arXiv:2607.04230)** — real-time software rasterization with
  *minimal hardware support* and distance-based LOD. Verdict: another proof that software paths win
  on compatibility-first hardware — the CPU-light philosophy has company.

**General GPU-driven / indirect rendering:**
- **GPU-driven cull + indirect draws on GL 4.3 compat** (compute-written command buffer over
  `GL_DRAW_INDIRECT_BUFFER`). Sources: `cpp-rendering.io/indirect-rendering/` (“a way to a million
  draw calls”), `ktstephano.github.io/rendering/opengl/mdi` (the indirect buffer is usable GPU-side
  memory), `vkguide.dev` GPU-driven chapter, Khronos Vulkan MDI sample best practices (max draw
  count, alignment). Honest note from Meshelium worth remembering: they *removed* GPU-written
  indirect commands when the API shape fought them — “the problem was removed, not answered”.
  Decide by measurement, not by fashion.
- **CPU voxel rendering / alternate terrain representations** (the user’s request to research this):
  - Voxel Space (NovaLogic, Kyle Freeman; reconstructable in ~20 lines — `s-macke/VoxelSpace`):
    the historical proof that heightfield terrain is a *CPU* problem. 2.5D only; relevant as
    inspiration for far-terrain cheapness, not as a 1.12.2 replacement.
  - Sparse Voxel Octrees: Laine & Karras, *Efficient Sparse Voxel Octrees* (NVIDIA TR 2010);
    Crassin et al., *GigaVoxels* (I3D 2009) and Crassin 2012 GPU octree voxelization; CPU SVO
    raytracer `tunabrain/sparse-voxel-octrees` (multithreaded C++); `sp4cerat/Sparse-Voxel-Octree-Raycasting`
    (image-warping with frame-to-frame coherence); practical guide “sparse 64-trees”
    (`dubiousconst282.github.io`); arXiv 2412.04459 (sparse voxel rasterization) and arXiv 1911.06001
    (SVO animation). Verdict for us: a long-distance LOD voxel path is the only place this family
    pays; Meshelium’s owners explicitly rejected LOD, and Distant Horizons is the data-layer answer
    we cannot ship. Keep as a documented R&D branch, never the default path.
  - **Greedy meshing at build time**: Lysenko, *Meshing in Voxel Engines* parts 1–2 (0fps.net, 2012),
    reference implementation in the Rust `block-mesh` crate (`greedy_quads`). Meshelium’s measured
    numbers with the strictly-affine merge predicate: **5.9 %** fewer quads with smooth lighting on,
    **18 %** with it off, ~0.23 ms/frame at 64 chunks — *and they ship it off by default*. Any
    adoption must reproduce that measurement on our mesher before activation, and respect the
    predicate exactly (linear interpolation only reproduces affine fields; `textureGrad` on the
    unwrapped coordinate or the seams become a mip grid).
- **Explicitly out of scope:** mesh shaders, Vulkan, core profile, reversed Z — see
  `docs/research-2026-11-15-render-architecture.md` and kanban “Why not GL3/GL4 core”.

### P-9 — Settings and honesty (S)
- One user-visible **renderer mode** axis: `CPU-light` (default: minimal GPU features, maximum CPU
  batching, every GPU-assist off) ↔ `GPU-assist` (UBO/indirect/compute culling on where the device
  allows). Detection by capability, with the ability to override. The Meshelium status-screen
  pattern: one line that says ACTIVE / READY / NOT RENDERING and *why*, so a fallback is never a
  mystery.

---

## 4. Source dossier (verified 2026-11-15 unless noted)

**Academic / papers**
- **2020+:** Aokana, arXiv:2505.02017 (2025); Schütz et al., arXiv:2204.01287 (2022); CuRast,
  arXiv:2604.21749 (2026); LucidRaster, arXiv:2405.13364 (2024); StopThePop, arXiv:2402.00525
  (SIGGRAPH 2024, TOG 43(4)); arXiv:2505.18764 (2025, raster-target formats); NVGS,
  arXiv:2511.19202 (2025); TemporalGS, arXiv:2607.03390; strand software rasterization,
  arXiv:2607.04230; Sparse Voxels Rasterization, arXiv:2412.04459 (CVPR 2025, code:
  `github.com/NVlabs/svraster`); arXiv:1911.06001 (SVO animation).
  Search interface used: `arxiv.org/search/?searchtype=all&query=…` (the Atom API rate-limited to
  503/429 under parallel queries).
- Mattausch, Bittner, Wimmer — *CHC++: Coherent Hierarchical Culling Revisited*, CGF/Eurographics
  2008. Draft PDF: `dcgi.fel.cvut.cz/home/bittner/publications/chc++.pdf`; abstract:
  `onlinelibrary.wiley.com/doi/abs/10.1111/j.1467-8659.2008.01119.x`.
- Bittner et al. — *Coherent Hierarchical Culling: Hardware Occlusion Queries Made Practical*, 2004:
  `cg.tuwien.ac.at/research/publications/2004/Bittner-2004-CHC/`.
- Laine & Karras — *Efficient Sparse Voxel Octrees — Analysis, Extensions, and Implementation*,
  NVIDIA TR 2010: `research.nvidia.com/sites/default/files/pubs/2010-02_Efficient-Sparse-Voxel/…`.
- Crassin et al. — *GigaVoxels: ray-guided streaming for efficient and detailed voxel rendering*,
  I3D 2009 (`dl.acm.org/doi/10.1145/1507149.1507152`); Crassin 2012 — octree-based sparse
  voxelization (`research.nvidia.com/labs/rtr/publication/crassin2012voxelization/`).
- arXiv 2412.04459 — *Sparse Voxels Rasterization*; arXiv 1911.06001 — *Efficient Animation of Sparse
  Voxel Octrees for Real-Time Ray Tracing*.

**Minecraft-specific engineering**
- Lysenko — *Meshing in Voxel Engines* / “Meshing in a Minecraft Game” parts 1–2, 0fps.net 2012;
  `docs.rs/block-mesh` (`greedy_quads`) is the maintained reference implementation;
  `voxel.wiki/wiki/meshing-greedy/` as an index.
- Voxel Space: `github.com/s-macke/VoxelSpace` + `s-macke.github.io/VoxelSpace/` (Comanche, 1992,
  Kyle Freeman / NovaLogic; ray-cast column rendering, height+color map).
- Meshelium — `docs/TECHNICAL.md` (`ded811/Meshelium`): coverage guard, two-phase occlusion,
  ping-pong frame stamps, fenced F+3 readback, elastic arena, measured workgroups, greedy-meshing
  numbers, reversed-Z recon, the 120-chunk signed-byte ceiling.
- Nvidium — `MCRcortex/nvidium` (NVIDIA-only GL mesh-shader terrain, sparse 80 GB arena).
- Modern Sodium (local tree) — `CompactChunkVertex` (20 B), `UniformBufferManager` (std140 UBOs),
  `VisibilityEncoding` (64-bit face graph), `OcclusionCuller`/`CullTask` (async cull), BSP
  translucency sort (`BSPWorkspace`, `TopoGraphSorting`), job budgets.
- Iris 26.x (local tree) — `ShaderLoadingMap` (lazy keyed programs), `WorldRenderingPhase` machine,
  per-stage transformers. Oculus 1.20.1 (local tree) — `FeatureFlags` set, `at_midBlock.w` emission.
- OptiFine 1.12.2 bytecode (our own `javap` pass; `I:\MINECRAFT_MODS\OptiFineSrc\`) — the attribute
  contract (10/11/12) and `mc_Entity` packing (blockId, renderType, metadata).

**General GPU-driven rendering**
- `cpp-rendering.io/indirect-rendering/`; `ktstephano.github.io/rendering/opengl/mdi`;
  `vkguide.dev/docs/gpudriven/gpu_driven_engines/`; Khronos Vulkan “GPU Rendering and Multi-Draw
  Indirect” sample; `salivity.github.io` MDI articles.

---

## 5. Case studies: people who built their own engine-level solution

The user’s reference point was SpacetimeDB; these are the others worth stealing mindset from.

- **Clockwork Labs — SpacetimeDB / BitCraft Online.** A relational DB *with application logic inside
  it* (modules to WASM/V8, in-memory-first), built because their MMO needed a backend that was not
  “game server in front of database”. Verified: `spacetimedb.com`, `github.com/clockworklabs`,
  “designed and engineered by Clockwork Labs, the company behind BitCraft Online”
  (`clockworklabs.com`). Lesson for us: the layer that *looks* mandatory (a separate render-thread
  mediation layer; a separate “server”) is sometimes the thing to merge — the same instinct as
  “offsets live in the GPU-visible buffer, not in a per-draw CPU call”.
- **Niklas Frykholm (Niklas Gray) — Bitsquid → Autodesk Stingray → Our Machinery.** Handle-based
  renderer with a single render-thread command stream: “all code should go via the API using the
  handle and never poke into resources directly” (gamedev.net renderer-design thread); the blog
  archive is `ruby0x1.github.io/machinery_blog_archive/` (shader system design, mesh shaders in
  2022.4, one-button builds). Lesson: our `IrisRenderSystem` bind-then-leave pattern is exactly the
  “poking into resources directly” his model exists to prevent.
- **Casey Muratori — Handmade Hero / Performance-Aware Programming.** “A complete game with every
  line explained”; the performance course is the modern statement of data-oriented thinking
  (`hero.handmade.network`, Molly Rocket channel; “Clean Code — Horrible Performance” talk). Lesson:
  the CPU side of a Minecraft frame is a cache problem first, an algorithm problem second.
- **MCRcortex — Nvidium.** Proved GPU-driven mesh-shader terrain in Minecraft; the sparse-arena +
  indirect-command architecture; documented and LGPL so Meshelium could inherit it.
- **ded811 — Meshelium.** Took the idea cross-vendor *and* onto the game’s own backend, redesigned
  every piece that did not survive the translation, and wrote the best design record in the space
  (`docs/TECHNICAL.md`).
- **JellySquid — Sodium** (and its continuation, CaffeineMC) — the whole lineage our renderer lives
  in; 0.2→0.5 evolution is a masterclass in “move work off the render thread”.
- **grondag — Canvas Renderer / FREX** — material-state encoding in vertex data rather than driver
  state; the shader system as a first-class compile/patch pipeline (`vram-guild/canvas`).
- **Kyle Freeman / NovaLogic — Voxel Space (1992)** — the original “voxel terrain is a CPU problem”
  proof, still readable in 20 lines.
- (Mentioned by the user as the example; not Minecraft but the same species of decision.)

---

## 6. Non-goals (do not reopen during this plan)

Core-profile context, Vulkan, mesh shaders, reversed Z, changing the OptiFine attribute contract
(A-01 is the contract), adding LOD/Distant-Horizons-like systems as a dependency, and any
“rewrite the renderer” card. If a card starts to look like a rewrite, it is rejected and filed as
research instead.

## 7. Definition of done for the whole plan

- Harness shows, on the low-end leg, a stated frame-time target at 16 chunks with a representative
  pack, with allocation count and draw count both down vs the P-0 base measurement.
- No pack regresses: the 16-pack audit set loads and renders identically to the pre-plan baseline
  (screenshots diff-able), i.e. the compat work is not paid for with perf.
- Every shipped card carries its before/after numbers in this file; unmeasured cards stay in the
  research section.
