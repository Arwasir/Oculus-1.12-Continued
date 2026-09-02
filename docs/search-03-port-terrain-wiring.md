# Search brief: our 1.12.2 port — terrain wiring (activeProgram swap)

Goal: trace our port's terrain render path and find where the reference's
`compileProgram` `@Redirect` would set up something our HEAD-inject
`activeProgram` swap does not.

## Question to answer

1. `MixinChunkRenderShaderBackend.iris$beginSodiumTerrain`
   (compat/sodium/mixin/shader_overrides): what does it set
   (`activeProgram=IrisChunkProgram`?), and what does it call
   (`beginSodiumTerrainRendering` → `matchPass` → `beginPass`)?
2. `DeferredWorldRenderingPipeline`: `beginPass(Pass)` — does it bind the gbuffer
   FBO and set `isMainBound`? `matchPass` — what gates on `isMainBound`?
   `begin(BlockRenderPass)` @~1464 — how does it bridge to Relictium? `end(pass)`
   — what does it unbind?
3. `IrisChunkProgramOverrides.createShader` — confirm the `bindAttribute` list
   (`iris_Pos`→POSITION etc.) and that it builds an `IrisChunkProgram` extending
   Relictium `ChunkProgram`.
4. Does anything set up the VAO / vertex format for the gbuffer program, or is
   that left to Relictium's `ChunkRenderShaderBackend` (which may assume the
   default chunk program's format)? Identify the gap vs reference.

## Files to read (under I:\MINECRAFT_MODS\Oculus-1.12_\src\main\java)

- `net/coderbot/iris/compat/sodium/mixin/shader_overrides/MixinChunkRenderShaderBackend.java`
- `net/coderbot/iris/compat/sodium/impl/shader_overrides/IrisChunkProgramOverrides.java`
- `net/coderbot/iris/compat/sodium/impl/shader_overrides/IrisChunkProgram.java`
- `net/coderbot/iris/pipeline/DeferredWorldRenderingPipeline.java` (beginPass, matchPass, begin(BlockRenderPass), end)
- `net/coderbot/iris/pipeline/SodiumTerrainPipeline.java`

## Output (under 40 lines)

The exact call sequence for one terrain pass, and the specific gap vs the
reference's `compileProgram` `@Redirect`, with file:line citations.
