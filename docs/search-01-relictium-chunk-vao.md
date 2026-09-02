# Search brief: Relictium chunk draw — VAO / vertex-format / attribute setup

Goal: determine how Relictium (Sodium 1.12.2 port) submits chunk terrain
geometry and whether the vertex attributes it enables match the locations our
Oculus port binds for the gbuffer program.

## Question to answer

1. In `MultidrawChunkRenderBackend.render()` (around line 371,
   `multiDrawArraysIndirect`) and `ChunkRenderShaderBackend.begin(pass)`
   (around line 93): where are the chunk vertex attributes enabled / bound?
   Is a VAO bound? What vertex format (`XHFPModelVertexType` / `ModelVertexType`)
   is used?
2. What are the numeric values of
   `me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderBindingPoints`
   (POSITION, COLOR, TEX_COORD, LIGHT_COORD, MODEL_OFFSET, and any NORMAL /
   TANGENT / MID_TEX_COORD / BLOCK_ID / MID_BLOCK if present)?
3. Does the chunk vertex format feed data at exactly those binding-point
   locations? I.e. would a program that binds attributes at those locations
   (our port binds `iris_Pos`@POSITION, `iris_Color`@COLOR, `iris_TexCoord`@TEX_COORD,
   `iris_LightCoord`@LIGHT_COORD, `iris_ModelOffset`@MODEL_OFFSET, `iris_Normal`@NORMAL,
   `at_tangent`@TANGENT, `mc_midTexCoord`@MID_TEX_COORD, `mc_Entity`@BLOCK_ID,
   `at_midBlock`@MID_BLOCK) receive correct vertex data?
4. Any place where the VAO or vertex format is set up per-program (i.e. would a
   swapped-in gbuffer program need different VAO state than the default chunk
   program)?

## Files to read (under I:\MINECRAFT_MODS\Relictium\src\main\java)

- `me/jellysquid/mods/sodium/client/render/chunk/backends/multidraw/MultidrawChunkRenderBackend.java`
- `me/jellysquid/mods/sodium/client/render/chunk/shader/ChunkRenderShaderBackend.java`
- `me/jellysquid/mods/sodium/client/render/chunk/shader/ChunkShaderBindingPoints.java`
- `me/jellysquid/mods/sodium/client/render/chunk/shader/ChunkProgram.java` (setup)
- `me/jellysquid/mods/sodium/client/render/chunk/vertex/*` (XHFPModelVertexType, ModelVertexType, VertexFormat)
- `me/jellysquid/mods/sodium/client/render/chunk/ChunkCameraContext.java` (if relevant)

## Output (under 40 lines)

Concise answers to 1–4 with file:line citations. State explicitly whether our
port's `bindAttribute` locations are consistent with Relictium's chunk draw, or
where they diverge.
