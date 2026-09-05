package net.coderbot.iris.mixin.vertices.immediate;

import net.coderbot.iris.Iris;
import net.coderbot.iris.Probe;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.vertices.ImmediateState;
import net.minecraft.client.renderer.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

@Mixin(targets = "net.minecraft.client.renderer.WorldVertexBufferUploader")
public class MixinBufferSource {

    private boolean iris$notRenderingLevel() {
        return !ImmediateState.isRenderingLevel;
    }

    // TEMPORARY [ENTPHASE] probe throttle + change detection (mob-sky-texture hunt,
    // 2026-09-05). Listed in docs/agent-handoff.md cleanup.
    @Unique
    private static int iris$entPhaseCounter = 0;
    @Unique
    private static String iris$lastEntPhaseKey = "";

    @Inject(method = "draw", at = @At("HEAD"), require = 0)
    private void iris$beforeDraw(BufferBuilder buffer, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::syncProgram);
        // TEMPORARY [ENTPHASE] probe: which pipeline phase + GL program is live on
        // vanilla immediate draws (entities/particles/hand/sky quads)? Entities drawn
        // under SKY/CUSTOM_SKY phase (or a sky program) = phase-stuck root for the
        // mob-sky-texture symptom. Reads run ~every 3s (sync points); change-detection
        // guarantees every distinct phase/program combo logs at least once.
        if ((iris$entPhaseCounter++ % 180) == 0) {
            String phase = Iris.getPipelineManager().getPipeline().map(p -> p.getPhase().toString()).orElse("none");
            int prog = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
            int fb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            String key = phase + "|" + prog + "|" + unit + "|" + fb;
            if (!key.equals(iris$lastEntPhaseKey)) {
                iris$lastEntPhaseKey = key;
                Probe.log("ENTPHASE", "phase=" + phase + " prog=" + prog + " unit=" + unit + " fb=" + fb);
            }
        }
    }
}
