package net.coderbot.iris.uniforms;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.JomlConversions;
import net.coderbot.iris.gl.state.StateUpdateNotifiers;
import net.coderbot.iris.gl.uniform.DynamicUniformHolder;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.layer.GbufferPrograms;
import net.coderbot.iris.mixin.GlStateManagerAccessor;
import net.coderbot.iris.mixin.statelisteners.BooleanStateAccessor;
import net.coderbot.iris.shaderpack.IdMap;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.texture.TextureInfoCache;
import net.coderbot.iris.texture.TextureInfoCache.TextureInfo;
import net.coderbot.iris.texture.TextureTracker;
import net.coderbot.iris.uniforms.transforms.SmoothedFloat;
import net.coderbot.iris.uniforms.transforms.SmoothedVec2f;
import net.coderbot.iris.vendored.joml.Math;
import net.coderbot.iris.vendored.joml.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.material.Material;
import net.minecraft.potion.PotionEffect;
import net.minecraft.init.MobEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.util.math.Vec3d;

import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.*;

public final class CommonUniforms {
    private static final Minecraft client = Minecraft.getMinecraft();
    private static final Vector2i ZERO_VECTOR_2i = new Vector2i();
    private static final Vector4i ZERO_VECTOR_4i = new Vector4i(0, 0, 0, 0);
    private static final Vector3d ZERO_VECTOR_3d = new Vector3d();

    static {
        GbufferPrograms.init();
        TextureTracker.INSTANCE.toString();
    }

    private CommonUniforms() {
        // no construction allowed
    }

    public static void addCommonUniforms(DynamicUniformHolder uniforms, IdMap idMap, PackDirectives directives, FrameUpdateNotifier updateNotifier) {
        CameraUniforms.addCameraUniforms(uniforms, updateNotifier);
        ViewportUniforms.addViewportUniforms(uniforms);
        WorldTimeUniforms.addWorldTimeUniforms(uniforms);
        SystemTimeUniforms.addSystemTimeUniforms(uniforms);
        BiomeUniforms.addBiomeUniforms(uniforms);
        new CelestialUniforms(directives != null ? directives.getSunPathRotation() : 0.0f).addCelestialUniforms(uniforms);
        IdMapUniforms.addIdMapUniforms(updateNotifier, uniforms, idMap, directives != null && directives.isOldHandLight());
        IrisExclusiveUniforms.addIrisExclusiveUniforms(uniforms);
        if (directives != null) {
            MatrixUniforms.addMatrixUniforms(uniforms, directives);
        }
        // HardcodedCustomUniforms is deliberately NOT registered here. It was a shim for packs that
        // declared `uniform.<type>.<name>` in shaders.properties while Iris had no expression engine;
        // newest Oculus keeps the class but never calls it. Registering it now would shadow the
        // pack's own definitions (e.g. Mellow's `uniform.float.timeAngle`) and make
        // ProgramUniforms.location() reject the custom uniform as a duplicate.
        FogUniforms.addFogUniforms(uniforms);

        uniforms.uniform2i("atlasSize", () -> {
            int glId = GlStateManagerAccessor.getTEXTURES()[0].textureName;

            AbstractTexture texture = TextureTracker.INSTANCE.getTexture(glId);
            if (texture instanceof TextureMap) {
                TextureInfo info = TextureInfoCache.INSTANCE.getInfo(glId);
                return new Vector2i(info.getWidth(), info.getHeight());
            }

            return ZERO_VECTOR_2i;
        }, StateUpdateNotifiers.bindTextureNotifier);

        uniforms.uniform2i("gtextureSize", () -> {
            int glId = GlStateManagerAccessor.getTEXTURES()[0].textureName;

            TextureInfo info = TextureInfoCache.INSTANCE.getInfo(glId);
            return new Vector2i(info.getWidth(), info.getHeight());

        }, StateUpdateNotifiers.bindTextureNotifier);

        uniforms.uniform4i("blendFunc", () -> {
            GlStateManager.BlendState blend = GlStateManagerAccessor.getBLEND();

            if (((BooleanStateAccessor) blend.blend).isEnabled()) {
                return new Vector4i(blend.srcFactor, blend.dstFactor, blend.srcFactorAlpha, blend.dstFactorAlpha);
            } else {
                return ZERO_VECTOR_4i;
            }
        }, StateUpdateNotifiers.blendFuncNotifier);

        uniforms.uniform1i("renderStage", () -> GbufferPrograms.getCurrentPhase().ordinal(), StateUpdateNotifiers.phaseChangeNotifier);

        CommonUniforms.generalCommonUniforms(uniforms, updateNotifier, directives);
    }

    /**
     * Registers the subset of common uniforms that can be expressed through the plain
     * {@link UniformHolder} API. Used only to seed the fixed inputs of the custom uniform
     * expression engine, mirroring Oculus' {@code CommonUniforms.addNonDynamicUniforms}.
     *
     * <p>Uniforms that require a {@link net.coderbot.iris.gl.state.ValueUpdateNotifier}
     * (IdMapUniforms, FogUniforms) are intentionally absent: the fixed-input holder has no
     * notifier plumbing, and Oculus' list likewise contains only non-notified mirrors.
     */
    public static void addNonDynamicUniforms(UniformHolder uniforms, IdMap idMap, PackDirectives directives, FrameUpdateNotifier updateNotifier) {
        CameraUniforms.addCameraUniforms(uniforms, updateNotifier);
        ViewportUniforms.addViewportUniforms(uniforms);
        WorldTimeUniforms.addWorldTimeUniforms(uniforms);
        SystemTimeUniforms.addSystemTimeUniforms(uniforms);
        BiomeUniforms.addBiomeUniforms(uniforms);
        new CelestialUniforms(directives != null ? directives.getSunPathRotation() : 0.0f).addCelestialUniforms(uniforms);
        IrisExclusiveUniforms.addIrisExclusiveUniforms(uniforms);

        if (directives != null) {
            MatrixUniforms.addMatrixUniforms(uniforms, directives);
        }

        generalCommonUniforms(uniforms, updateNotifier, directives);
    }

    public static void generalCommonUniforms(UniformHolder uniforms, FrameUpdateNotifier updateNotifier, PackDirectives directives) {
        ExternallyManagedUniforms.addExternallyManagedUniforms116(uniforms);

        if (directives == null) return;

        SmoothedVec2f eyeBrightnessSmooth = new SmoothedVec2f(directives.getEyeBrightnessHalfLife(), directives.getEyeBrightnessHalfLife(), CommonUniforms::getEyeBrightness, updateNotifier);

        uniforms
                .uniform1b(PER_FRAME, "hideGUI", () -> client.gameSettings.hideGUI)
                .uniform1i(PER_FRAME, "isEyeInWater", CommonUniforms::isEyeInWater)
                .uniform1f(PER_FRAME, "blindness", CommonUniforms::getBlindness)
                .uniform1f(PER_FRAME, "nightVision", CommonUniforms::getNightVision)
                // 1.12.2 has no Darkness effect, so modern Oculus' factor is always its
                // "effect absent" value of zero. Registering the value keeps pack custom
                // uniforms that reference darknessFactor resolvable.
                .uniform1f(PER_FRAME, "darknessFactor", () -> 0.0F)
                .uniform1b(PER_FRAME, "is_sneaking", CommonUniforms::isSneaking)
                .uniform1b(PER_FRAME, "is_sprinting", CommonUniforms::isSprinting)
                .uniform1b(PER_FRAME, "is_hurt", CommonUniforms::isHurt)
                .uniform1b(PER_FRAME, "is_invisible", CommonUniforms::isInvisible)
                .uniform1b(PER_FRAME, "is_burning", CommonUniforms::isBurning)
                .uniform1b(PER_FRAME, "is_on_ground", CommonUniforms::isOnGround)
                .uniform1f(PER_FRAME, "screenBrightness", () -> client.gameSettings.gammaSetting)
                .uniform4f(ONCE, "entityColor", () -> new Vector4f(0, 0, 0, 0))
                .uniform1f(ONCE, "pi", () -> (float) Math.PI)
                .uniform1f(PER_TICK, "playerMood", CommonUniforms::getPlayerMood)
                .uniform2i(PER_FRAME, "eyeBrightness", CommonUniforms::getEyeBrightness)
                .uniform2i(PER_FRAME, "eyeBrightnessSmooth", () -> {
                    Vector2f smoothed = eyeBrightnessSmooth.get();
                    return new Vector2i((int) smoothed.x(), (int) smoothed.y());
                })
                .uniform1f(PER_TICK, "rainStrength", CommonUniforms::getRainStrength)
                .uniform1f(PER_TICK, "wetness", new SmoothedFloat(directives.getWetnessHalfLife(), directives.getDrynessHalfLife(), CommonUniforms::getRainStrength, updateNotifier))
                .uniform3d(PER_FRAME, "skyColor", CommonUniforms::getSkyColor)
                .uniform3d(PER_FRAME, "fogColor", CapturedRenderingState.INSTANCE::getFogColor)
                // OptiFine-standard shadow/config uniforms (added 2026-09-25 for
                // pack parity; Complementary hardcodes distance/resolution as consts,
                // but other packs read these live).
                .uniform1f(PER_FRAME, "sunPathRotation", () -> directives.getSunPathRotation())
                .uniform1f(PER_FRAME, "shadowDistance", () -> directives.getShadowDirectives().getDistance())
                .uniform1i(PER_FRAME, "shadowMapResolution", ShadowRenderTargets::getCurrentResolution);
    }

    private static boolean isOnGround() {
        return client.player != null && client.player.onGround;
    }

    private static boolean isHurt() {
        if (client.player != null) {
            return client.player.hurtTime > 0;
        } else {
            return false;
        }
    }

    private static boolean isInvisible() {
        if (client.player != null) {
            return client.player.isInvisible();
        } else {
            return false;
        }
    }

    private static boolean isBurning() {
        if (client.player != null) {
            return client.player.isBurning();
        } else {
            return false;
        }
    }

    private static boolean isSneaking() {
        if (client.player != null) {
            return client.player.isSneaking();
        } else {
            return false;
        }
    }

    private static boolean isSprinting() {
        if (client.player != null) {
            return client.player.isSprinting();
        } else {
            return false;
        }
    }

    private static Vector3d getSkyColor() {
        if (client.world == null || client.getRenderViewEntity() == null) {
            return ZERO_VECTOR_3d;
        }

        return JomlConversions.fromVec3(client.world.getSkyColor(client.getRenderViewEntity(),
                CapturedRenderingState.INSTANCE.getTickDelta()));
    }

    static float getBlindness() {
        Entity cameraEntity = client.getRenderViewEntity();

        if (cameraEntity instanceof EntityLivingBase) {
            PotionEffect blindness = ((EntityLivingBase) cameraEntity).getActivePotionEffect(MobEffects.BLINDNESS);

            if (blindness != null) {
                return Math.clamp(0.0F, 1.0F, blindness.getDuration() / 20.0F);
            }
        }

        return 0.0F;
    }

    private static float getPlayerMood() {
        if (!(client.getRenderViewEntity() instanceof EntityPlayerSP)) {
            return 0.0F;
        }

        return 0.0F;
    }

    static float getRainStrength() {
        if (client.world == null) {
            return 0f;
        }

        return Math.clamp(0.0F, 1.0F,
                client.world.getRainStrength(CapturedRenderingState.INSTANCE.getTickDelta()));
    }

    private static Vector2i getEyeBrightness() {
        if (client.getRenderViewEntity() == null || client.world == null) {
            return ZERO_VECTOR_2i;
        }

        Vec3d feet = client.getRenderViewEntity().getPositionVector();
        Vec3d eyes = new Vec3d(feet.x, client.getRenderViewEntity().posY + client.getRenderViewEntity().getEyeHeight(), feet.z);
        BlockPos eyeBlockPos = new BlockPos(eyes);

        int blockLight = client.world.getLightFor(EnumSkyBlock.BLOCK, eyeBlockPos);
        int skyLight = client.world.getLightFor(EnumSkyBlock.SKY, eyeBlockPos);

        return new Vector2i(blockLight * 16, skyLight * 16);
    }

    private static float getNightVision() {
        Entity cameraEntity = client.getRenderViewEntity();

        if (cameraEntity instanceof EntityLivingBase) {
            EntityLivingBase livingEntity = (EntityLivingBase) cameraEntity;

            if (livingEntity.isPotionActive(MobEffects.NIGHT_VISION)) {
                PotionEffect effect = livingEntity.getActivePotionEffect(MobEffects.NIGHT_VISION);
                if (effect != null) {
                    int duration = effect.getDuration();
                    float nightVisionStrength = duration > 200 ? 1.0F : (float) duration / 200.0F;

                    if (nightVisionStrength > 0) {
                        return Math.clamp(0.0F, 1.0F, nightVisionStrength);
                    }
                }
            }
        }

        return 0.0F;
    }

    public static int isEyeInWater() {
        Entity player = client.player;
        if (player == null) return 0;
        if (player.isInsideOfMaterial(Material.WATER)) return 1;
        if (player.isInsideOfMaterial(Material.LAVA)) return 2;
        return 0;
    }
}
