package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class MixinLevelRenderer {
    @Unique
    private boolean iris$wasShadowsActive;

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"), require = 0)
    private void iris$beginLevelRender(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        CapturedRenderingState.INSTANCE.setTickDelta(partialTicks);
        SystemTimeUniforms.COUNTER.beginFrame();
        SystemTimeUniforms.TIMER.beginFrame(finishTimeNano);

        Program.unbind();

        Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.beginLevelRendering());
    }

    @Inject(method = "renderWorldPass", at = @At("RETURN"), require = 0)
    private void iris$endLevelRender(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            Minecraft.getMinecraft().profiler.endStartSection("iris_final");
            pipeline.finalizeLevelRendering();
        });
        Program.unbind();
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V"),
            require = 0)
    private void iris$renderTerrainShadows(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.renderShadows(null, null);
        });
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"), require = 0)
    private void iris$beginSky(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.CUSTOM_SKY));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V", shift = At.Shift.AFTER),
            require = 0)
    private void iris$endSky(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderClouds(FIDDD)V"), require = 0)
    private void iris$beginClouds(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.CLOUDS));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderClouds(FIDDD)V", shift = At.Shift.AFTER),
            require = 0)
    private void iris$endClouds(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderBlockLayer(Lnet/minecraft/client/renderer/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I"),
            require = 0)
    private void iris$beginTerrainLayer(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.TERRAIN_SOLID));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderBlockLayer(Lnet/minecraft/client/renderer/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I",
                    shift = At.Shift.AFTER), require = 0)
    private void iris$endTerrainLayer(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderRainSnow", at = @At("HEAD"), require = 0)
    private void iris$beginWeather(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.RAIN_SNOW));
    }

    @Inject(method = "renderRainSnow", at = @At("RETURN"), require = 0)
    private void iris$endWeather(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderWorldBorder(Lnet/minecraft/entity/Entity;F)V"),
            require = 0)
    private void iris$beginWorldBorder(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.WORLD_BORDER));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderWorldBorder(Lnet/minecraft/entity/Entity;F)V",
                    shift = At.Shift.AFTER), require = 0)
    private void iris$endWorldBorder(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleManager;renderParticles(Lnet/minecraft/entity/Entity;F)V"),
            require = 0)
    private void iris$beginParticles(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.PARTICLES));
    }

    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleManager;renderParticles(Lnet/minecraft/entity/Entity;F)V",
                    shift = At.Shift.AFTER), require = 0)
    private void iris$endParticles(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }
}
