# Search brief: modern Iris (reference) terrain-through-Sodium mechanism

Goal: fully trace how modern Iris (I:\MINECRAFT_MODS\Iris) renders block terrain
through its bundled Sodium fork, so we can compare with our 1.12.2 port and find
what our port is missing.

## Question to answer

1. `MixinShaderChunkRenderer` (compat/sodium/mixin): the `@Redirect` on
   `compileProgram` — what does it return, and how does it bind the gbuffer FBO?
   Cite the exact method and lines.
2. `SodiumPrograms.buildProgram` (pipeline/programs): how are the gbuffer chunk
   program's attributes bound (`a_Position`→ATTRIBUTE_POSITION, etc.)? What
   binding-point class/values? Does the program go through Sodium's own
   `compileProgram` path so the vertex format / VAO matches the chunk draw?
3. How does the chunk draw actually submit geometry with the gbuffer program?
   (ShaderChunkRenderer / ChunkRenderBackend — find the class Iris uses and the
   `render()` that issues the draw with the gbuffer program + FBO bound.)
4. Summarize the reference terrain draw path as a numbered sequence, and note
   the ONE mechanism our port lacks (we set `activeProgram=IrisChunkProgram` in a
   HEAD inject in `MixinChunkRenderShaderBackend` instead of a `compileProgram`
   `@Redirect`).

## Files to read (under I:\MINECRAFT_MODS\Iris)

- `common/src/main/java/net/irisshaders/iris/compat/sodium/mixin/MixinShaderChunkRenderer.java`
- `common/src/main/java/net/irisshaders/iris/pipeline/programs/SodiumPrograms.java`
- any `compat/sodium/mixin/*` that touches chunk rendering / FBO binding
- the Sodium chunk renderer class Iris bundles (search for `compileProgram` /
  `getSodiumPrograms` usage)

## Output (under 40 lines)

Numbered terrain draw sequence + the specific missing mechanism in our port,
with file:line citations.
