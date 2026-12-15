package net.coderbot.iris.uniforms;

import net.coderbot.iris.JomlConversions;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.gui.option.IrisVideoSettings;
import net.coderbot.iris.vendored.joml.Math;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.world.DimensionType;
import net.minecraft.world.GameType;
import net.minecraft.util.math.Vec3d;

import java.util.Objects;
import java.util.stream.StreamSupport;

public class IrisExclusiveUniforms {
    public static void addIrisExclusiveUniforms(UniformHolder uniforms) {
        WorldInfoUniforms.addWorldInfoUniforms(uniforms);

        uniforms.uniform1i(UniformUpdateFrequency.PER_TICK, "currentColorSpace", () -> IrisVideoSettings.colorSpace.ordinal());

        //All Iris-exclusive uniforms (uniforms which do not exist in either OptiFine or ShadersMod) should be registered here.
        uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, "thunderStrength", IrisExclusiveUniforms::getThunderStrength);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerHealth", IrisExclusiveUniforms::getCurrentHealth);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerHealth", IrisExclusiveUniforms::getMaxHealth);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerHunger", IrisExclusiveUniforms::getCurrentHunger);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerHunger", () -> 20);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "currentPlayerAir", IrisExclusiveUniforms::getCurrentAir);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "maxPlayerAir", IrisExclusiveUniforms::getMaxAir);
        uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "firstPersonCamera", IrisExclusiveUniforms::isFirstPersonCamera);
        uniforms.uniform1b(UniformUpdateFrequency.PER_TICK, "isSpectator", IrisExclusiveUniforms::isSpectator);
        uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "eyePosition", IrisExclusiveUniforms::getEyePosition);
        uniforms.uniform1f(UniformUpdateFrequency.PER_TICK, "cloudTime", IrisExclusiveUniforms::getCloudTime);
        uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "relativeEyePosition", () -> CameraUniforms.getUnshiftedCameraPosition().sub(getEyePosition()));
        uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "playerLookVector", () -> {
            Entity viewEntity = Minecraft.getMinecraft().getRenderViewEntity();
            if (viewEntity == null) return new Vector3d();
            return JomlConversions.fromVec3(viewEntity.getLook(CapturedRenderingState.INSTANCE.getTickDelta()));
        });
        uniforms.uniform3d(UniformUpdateFrequency.PER_FRAME, "playerBodyVector", () -> {
            Entity viewEntity = Minecraft.getMinecraft().getRenderViewEntity();
            if (viewEntity == null) return new Vector3d();
            float yaw = (float) Math.toRadians(viewEntity.rotationYaw);
            return new Vector3d(-Math.sin(yaw), 0, Math.cos(yaw));
        });
        Vector4f zero = new Vector4f(0, 0, 0, 0);
        uniforms.uniform4f(UniformUpdateFrequency.PER_TICK, "lightningBoltPosition", () -> {
            if (Minecraft.getMinecraft().world != null) {
                return StreamSupport.stream(Minecraft.getMinecraft().world.loadedEntityList.spliterator(), false).filter(bolt -> bolt instanceof EntityLightningBolt).findAny().map(bolt -> {
                    Vector3d unshiftedCameraPosition = CameraUniforms.getUnshiftedCameraPosition();
                    Vec3d vec3 = bolt.getPositionVector();
                    return new Vector4f((float) (vec3.x - unshiftedCameraPosition.x), (float) (vec3.y - unshiftedCameraPosition.y), (float) (vec3.z - unshiftedCameraPosition.z), 1);
                }).orElse(zero);
            } else {
                return zero;
            }
        });
    }

    private static float getThunderStrength() {
        // Note: Ensure this is in the range of 0 to 1 - some custom servers send out of range values.
        if (Minecraft.getMinecraft().world == null) return 0.0F;
        return Minecraft.getMinecraft().world.isThundering() ? 1.0F : 0.0F;
    }

    private static float getCloudTime() {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null) {
            return 0.0F;
        }
        // Matches modern Iris (mixin/MixinLevelRenderer.java:131):
        //   ((gameTime % (cloudTextureWidth * 400)) + tickDelta) * 0.03
        // Vanilla 1.12.2's clouds.png is 256x256, so the wrap period is the same
        // 256 * 400 = 102400 ticks (cloudTime wraps at 3072.0). World#getTotalWorldTime
        // is the 1.12.2 equivalent of modern level.getGameTime() (the same value
        // ProgramUniforms uses for PER_TICK scheduling) and the 0.03 multiplier is
        // the same one vanilla RenderGlobal.renderClouds uses for cloud drift.
        long gameTime = world.getTotalWorldTime();
        float tickDelta = CapturedRenderingState.INSTANCE.getTickDelta();
        return (gameTime % (256L * 400L) + tickDelta) * 0.03F;
    }

    private static float getCurrentHealth() {
        if (Minecraft.getMinecraft().player == null || Minecraft.getMinecraft().playerController.getCurrentGameType() != GameType.SURVIVAL) {
            return -1;
        }

        return Minecraft.getMinecraft().player.getHealth() / Minecraft.getMinecraft().player.getMaxHealth();
    }

    private static float getCurrentHunger() {
        if (Minecraft.getMinecraft().player == null || Minecraft.getMinecraft().playerController.getCurrentGameType() != GameType.SURVIVAL) {
            return -1;
        }

        return Minecraft.getMinecraft().player.getFoodStats().getFoodLevel() / 20f;
    }

    private static float getCurrentAir() {
        if (Minecraft.getMinecraft().player == null || Minecraft.getMinecraft().playerController.getCurrentGameType() != GameType.SURVIVAL) {
            return -1;
        }

        return (float) Minecraft.getMinecraft().player.getAir() / 300.0f;
    }

    private static float getMaxAir() {
        if (Minecraft.getMinecraft().player == null || Minecraft.getMinecraft().playerController.getCurrentGameType() != GameType.SURVIVAL) {
            return -1;
        }

        return 300.0f;
    }

    private static float getMaxHealth() {
        if (Minecraft.getMinecraft().player == null || Minecraft.getMinecraft().playerController.getCurrentGameType() != GameType.SURVIVAL) {
            return -1;
        }

        return Minecraft.getMinecraft().player.getMaxHealth();
    }

    private static boolean isFirstPersonCamera() {
        // thirdPersonView: 0 = first person, 1 = third person back, 2 = third person front
        return Minecraft.getMinecraft().gameSettings.thirdPersonView == 0;
    }

    private static boolean isSpectator() {
        return Minecraft.getMinecraft().playerController.getCurrentGameType() == GameType.SPECTATOR;
    }

    private static Vector3d getEyePosition() {
        Objects.requireNonNull(Minecraft.getMinecraft().getRenderViewEntity());
        Vec3d pos = Minecraft.getMinecraft().getRenderViewEntity().getPositionVector();
        double eyeHeight = Minecraft.getMinecraft().getRenderViewEntity().getEyeHeight();
        return new Vector3d(pos.x, pos.y + eyeHeight, pos.z);
    }

    public static class WorldInfoUniforms {
        public static void addWorldInfoUniforms(UniformHolder uniforms) {
            WorldClient level = Minecraft.getMinecraft().world;
            uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "bedrockLevel", () -> 0);
            uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, "cloudHeight", () -> {
                if (level != null) {
                    return level.provider.getCloudHeight();
                } else {
                    return 192.0f;
                }
            });
            uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "heightLimit", () -> {
                if (level != null) {
                    return level.getActualHeight();
                } else {
                    return 256;
                }
            });
            uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "logicalHeightLimit", () -> {
                if (level != null) {
                    return level.provider.getDimensionType() == DimensionType.NETHER ? 128 : 256;
                } else {
                    return 256;
                }
            });
            uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "hasCeiling", () -> {
                if (level != null) {
                    return level.provider.getDimensionType() == DimensionType.NETHER;
                } else {
                    return false;
                }
            });
            uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "hasSkylight", () -> {
                if (level != null) {
                    return level.provider.getDimensionType() == DimensionType.OVERWORLD;
                } else {
                    return true;
                }
            });
            uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, "ambientLight", () -> {
                if (level != null) {
                    DimensionType dimType = level.provider.getDimensionType();
                    if (dimType == DimensionType.NETHER) {
                        return 0.1f;
                    }
                    return 0.0f;
                } else {
                    return 0f;
                }
            });

        }
    }
}
