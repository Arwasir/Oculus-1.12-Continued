# Handoff: terrain-lighting debug (Oculus 1.12.2 port) — for the next AI

Date: 2026-09-12. Working copy: `I:\MINECRAFT_MODS\Oculus-1.12_` (trailing underscore).
Branch: `make_working_terrain`. Status vocabulary only:
`implemented / partially implemented / parsed only / compiled only / unverified / verified <date> / DEAD <what>`.

Build/deploy (exact): `$env:JAVA_HOME="N:\Programs\Java_8_ZULU"; .\gradlew.bat clean compileJava reobfJar --no-daemon`
in the working copy; deploy ONLY `build\libs\oculus-mc1.12.2-0.1.jar` → 
`G:\Minecraft\game\home\Forge 1.12.2\mods\oculus-mc1.12.2-0.1.jar` (+ `.bak-yyyyMMdd-HHmm` of the old one).
Never deploy `-dev`/`-all`. Active deployed build at time of writing: `lmmat=orig`, `solidred=false`,
`nodiscard=false`, `forkclip=true` (see `[BUILDSTAMP]` below). No new log probes may be added
(user rule: edits change behavior, never add observation).

## 1. Symptoms (ground truth from screenshots + logs)

- Shaders OFF: perfect picture (vanilla/Relictium path healthy). `verified 2026-09-12`.
- BSL_v8.4.01: terrain fully lit day AND night, torch pools visible. Water NOT rendered (separate open issue).
- ComplementaryUnbound_r5.2.2 and Sildurs (Vibrant Extreme + Enhanced Default): terrain PURE BLACK
  day and night; sky/sun/moon/clouds fine; entities (pig, player) colored; torch flames visible as
  sprites but cast no light pool; cutout foliage works (sky visible through leaf holes).
- After-final pixel floor ≈ 0.023–0.08 ≈ exactly `MINIMUM_LIGHT_MODE=4` floor
  (`0.07*pow2(1.5)*(0.45,0.475,0.6)*(1-lightmapYM)`), i.e. everything above the floor ≈ 0.
- F3 overlay: `[Oculus] Shadow Terrain: (Unavailable)`, `Shadow Distance Terrain: (Unavailable)`,
  `Shadow Entities: 129/129`; `Chunk Renderer: Multidraw, Submission Mode: Buffer`.
- Old symptoms already fixed this session: black leaf slabs (cutout revert `verified 2026-09-12`),
  sky-tilt/V-chain (rotation-only matrices `verified`), reload flakiness (11×R identical → `DEAD reload-race`).

## 2. Verified facts (source in parentheses)

- Correct build runs in game: `[BUILDSTAMP] forkclip=true solidred=false nodiscard=false lmmat=orig`
  (log-probe, sessions 12:37 and 13:50). Clean shutdowns, no crash, no MixinApplyError.
- `MVVALS`: model-view translation bob-scale (|t|≈1.6), camera in hundreds → V=FALSE live (log-probe).
- `SOLIDSTATE`: terrain draws bound=self (16=16), fb≈318/319, vp=2560×1372, tex0=10 (atlas), tex1=14.
- `UNIVALS`: modelScale=4.8828125E-4 (32/65536), textureScale=3.0517578E-5 (1/32768) — match XHFP.
- `PACKCFG`: Complementary `sun=true moon=true shadowDist=256.0`; BSL/Sildurs
  `shadowEntities=true shadowPlayer=false shadowBlockEntities=true`.
- GL errors are image-neutral: `[COMPOSITE] err=1282` in ALL packs incl. BSL; `[FINAL] err=0` always;
  `1281` appears only transiently around reloads. `DEAD 1281/1282-as-cause`.
- No shader compile/link failures in any pack (log-probe). One warning family:
  water program lacks `u_ModelViewProjectionMatrix/u_BlockTex/u_LightTex/...` (relevant to BSL water gap).
- Actual pack-switch order 13:49–13:55 (log, NOT the assumed order):
  Compl → OFF → Compl → OFF → BSL → ComplReimagined → Compl → SildursExtreme → Compl → BSL →
  SildursExtreme → SildursEnhancedDefault.

## 3. Pack-source comparison (the decisive analysis; sources in `I:\MINECRAFT_MODS\Shaders_examples\`)

BSL `program/gbuffers_terrain.glsl`:
- vsh: `texCoord=(TMM0*MTC0)` (476), `lmCoord=(TMM1*MTC1)` + clamp (478–479),
  `normal=normalize(gl_NormalMatrix*gl_Normal)` (483),
  `position=gbufferModelViewInverse*gl_ModelViewMatrix*gl_Vertex` (549),
  `gl_Position=gl_ProjectionMatrix*gbufferModelView*position` (558).
- fsh: albedo from atlas (138); ambient INDEPENDENT of vertex normals
  (`vanillaDiffuse` from NoU/NoE, 263–266; flat ≈0.36 even with zero normal);
  `sceneLighting=mix(ambientCol*lightmap.y, lightCol, fullShadow*shadowMult)` (forwardLighting 77–78);
  torch/blocklight from `lightmap.x` (93–94); handlight path exists (207).
- Conclusion: BSL stays lit with (a) zero vertex normals (flat ambient), (b) live `lmCoord` varying.
  BSL-day-bright PROVES: attribute `iris_LightCoord` (slot 3) + `iris_LightmapTextureMatrix` + atlas UVs
  + sun uniforms are all LIVE. It says nothing about the `lightmap` texture sampler
  (BSL terrain fsh never samples it — varying-only + handlight).

Complementary `shaders/program/gbuffers_terrain.glsl`:
- vsh: `lmCoord=GetLightMapCoordinates()` (402) = `(LMM*LightTexCoord)` + clamp (confirmed in patched
  dump `105_gbuffers_terrain_sodium.vsh:155–156`); `normal=...gl_Normal` (408);
  `gl_Position=ftransform()` (428) = fixed-function MVP (transformer renames to `iris_ftransform`).
- fsh: `DoLighting(...)` (315); outputs `DRAWBUFFERS:06` (335–337).
- `mainLighting.glsl`: `NdotL=dot(normalM,lightVec)` (61); shadow guarded by
  `NdotLM>0.0001` (117); **`shadowMult*=max(NdotLM*shadowTime,0.0)` (297)** — with zero normals this
  forces shadowMult=0; `sceneLighting=lightColorM*shadowMult+ambientColorM*ambientMult` (498);
  final `color*=pow2(shade*AO)*(block+scene²+min)+emission` (568–572).
- `lightAndAmbientColors.glsl:10`: `noonClearAmbientColor=pow(skyColor,0.65)*0.85` — day ambient
  depends on `skyColor` (definition not yet located — tooling gap, see §6).
- User profile (`shaderpacks/ComplementaryUnbound_r5.2.2.zip.txt`): `RP_MODE=0`, `COLORED_LIGHTING=384`,
  `MINIMUM_LIGHT_MODE=4`, `ANISOTROPIC_FILTER=8`, `COATED_TEXTURES=true`, `SHADOW_QUALITY=4`,
  `LIGHT_COLOR_MULTS=true`. POM key absent → POM state UNKNOWN (needs in-game check).

## 4. Root-cause candidate F1 (PROVEN missing in code, fix designed, NOT yet applied)

Relictium's region tessellation binds ONLY locations 0–3
(`MultidrawChunkRenderBackend.java:188–205`; oneshot twin `ChunkOneshotGraphicsState.java:74–81`;
`GlAbstractTessellation.bindAttributes:23–37` enables exactly the listed indices).
Our override program expects 10 attributes (`IrisChunkProgramOverrides.java:200–209`):
`iris_Pos→0, iris_Color→1, iris_TexCoord→2, iris_LightCoord→3`,
`iris_Normal→5, at_tangent→6, mc_midTexCoord→7, mc_Entity→8, at_midBlock→9`
(`IrisChunkShaderBindingPoints.java:11–15`).
Locations 5–9 are NEVER enabled in any terrain VAO → shader reads constant (0,0,0,1):
normals=(0,0,0) → NdotL=0 → no direct sun anywhere; tangents/midtex garbage → POM/materials broken;
block-id=0 → all `mat==0` branches (tolerated by both packs).
This ALONE explains: no sun shading in any pack; BSL survives via normal-independent ambient;
Complementary zeroes via line 297 (`shadowMult=0`) + dead ambient (needs F2 or POM-black-albedo).
Supporting: blocked POM check + unfed `mc_midTexCoord` would also break `ANISOTROPIC_FILTER=8`
sprite bounds (Compl vsh 464–469) and parallax UVs (black albedo → black regardless of light).

Fix design (our tree only, no Relictium rebuild):
- Two Redirect mixins on `CommandList.createTessellation(GlPrimitiveType,[LTessellationBinding;)GlTessellation`
  inside `createRegionTessellation` (private — fine for Mixin) and `ChunkOneshotGraphicsState.upload`.
  Append 5 bindings to every non-instanced entry that has exactly 4:
  indices via `IrisChunkShaderBindingPoints`, descriptors via
  `XHFPModelVertexType.VERTEX_FORMAT.getAttribute(IrisChunkMeshAttributes.{NORMAL,TANGENT,MID_TEX_COORD,BLOCK_ID,MID_BLOCK})`
  (enum values exist via `MixinChunkMeshAttribute`; `GlVertexFormat.getAttribute(T)` at
  `GlVertexFormat.java:33`; `GlVertexAttributeBinding(ShaderBindingPoint,GlVertexAttribute)`).
  Null-guard everything: if the format lacks iris elements, call through unchanged.
- Register both mixins in `mixins.oculus.json`, `remap=false` (Relictium targets, MCP names).
- Layout reference (`XHFPModelVertexType.java:18–32`): STRIDE 44; LIGHT@16 USHORT2 non-norm;
  MID_TEX@20 FLOAT2; TANGENT@28 BYTE4 norm; NORMAL@32 BYTE3 norm; BLOCK_ID@36 SHORT2; MID_BLOCK@40 BYTE3.
  Writer (`XHFPModelVertexBufferWriterNio.java:42–66`): UVs via `denormalizeVertexTextureFloatAsShort`,
  LIGHT raw (`light&0xFFFF`, `light>>16`).

## 5. Open threads (not dead, not verified)

- F2 `skyColor` chain: definition of `skyColor` in Complementary gbuffers path not located;
  `fogColor` capture mixin (`MixinEntityRenderer_FogColor`, remap=true, refmap ok) NEVER verified in world
  (the 22:56 build crashed at boot; later builds untested for it). If Complementary day ambient needs it → suspect.
- POM on/off in user's Complementary (fastest discriminator: Shader Options → parallax OFF; terrain appears
  flat-lit ⇒ POM×unfed-tangents confirmed as the albedo killer).
- `lmCoord=vec2(1.0)` forcing experiment (behavior-only edit in matrix supplier, NO probe): needs user go-ahead.
  Predicted: stays black (inputs already proven live by BSL) → redirects to output/shadowMult side.
- Shadows-OFF test in Complementary day (kills/frees the shadow branch independently).
- BSL water missing (translucent program; water uniform warnings in log) — separate slice.
- White flashes/double orb/floating grass quad (screens 10/11 prev. session) — likely moon+bloom, retest
  without shaders pending. `SOLIDSTATE` alphaTest flip across reload (false/0.5 fb=319 vs true/0.1 fb=58).
  Direct Buffers +215→+779 MiB across 11 reloads (watch-item). Translucent `drawFb=62/58 err=1282` (neutral?).

## 6. Tooling notes for the next AI

- Subagents: `port-docs` (notes/ledger), `mc-source` (vanilla 1.12.2 sigs), `iris-ref` (upstream Iris),
  `log-probe` (NEVER open `latest.log` yourself). Call `port-docs` first on untouched subsystems.
- The Grep tool returns `No files found` on `I:\MINECRAFT_MODS\Shaders_examples\...` paths
  (works on the repo and on `G:\...`). Workaround used: `Read` exact files; `rg` is NOT installed.
  `default.bash` runs PowerShell 5.1 (`; if ($?) {}` chaining, no `&&`).
- Reference trees: upstream Iris `C:\Users\arwar\AppData\Local\Temp\opencode\iris-upstream\` (temporary!);
  Relictium `I:\MINECRAFT_MODS\Relictium\src\main\java`; modern Iris `I:\MINECRAFT_MODS\Iris` (newer than
  baseline — report divergences, don't silently pick); patched dumps
  `G:\Minecraft\game\home\Forge 1.12.2\patched_shaders\` (REWRITTEN per session — only the LAST pack's
  dumps survive; old numbered dumps like `105_gbuffers_terrain_sodium.vsh` get wiped).
- Notes of the other agent live in `.opencode/notes/` (change-list, evidence-entry*, fix-v-chain*.patch,
  forge-workspace) — read before resurrecting anything; hypotheses marked DEAD there stay dead without
  new overturning evidence.
- After every deploy-and-play: log-probe, then reason, then append `docs/evidence-log.md` (finding or kill
  with source) + `docs/agent-handoff.md` (resume point). Nothing else.

## 7. Suggested order for the next AI

1. In-game POM-OFF confirmation (user, 30 s, no code). 2. Apply F1 VAO fix → `clean compileJava reobfJar` →
   deploy → play: expect lit terrain + real sun shading in Complementary/Sildurs. 3. If black persists,
   run `lmCoord=1` experiment (go-ahead) → then chase F2 (`skyColor`/`fogColor` provision) and the
   shadow-Phase-B slice (`Shadow Terrain: Unavailable`; fork renders terrain into shadowmap, port does not).
