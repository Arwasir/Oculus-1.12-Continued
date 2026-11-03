package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.ClippingHelper;
import net.minecraft.client.renderer.culling.ClippingHelperImpl;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TEMPORARY diagnostic probe (cleanup entry in docs/agent-handoff.md).
 *
 * <p>Question: the main pass builds its {@code Frustum} in {@code EntityRenderer.renderWorldPass}
 * (line 1334) and that object holds a reference to the {@code ClippingHelperImpl} singleton, whose
 * six planes are rewritten in place by every later {@code getInstance()}. The shadow pass is
 * injected before {@code setupTerrain} (line 1369), i.e. after the main frustum exists, so any
 * re-init between the two changes the planes the main pass culls with. 2026-10-29 the main pass
 * culled towards world north while the player faced ESE on three samples, which is exactly what a
 * frustum built from an identity model-view looks like.</p>
 *
 * <p>This probe reconstructs the camera yaw from the model-view matrix that produced the planes
 * and prints the first caller outside the culling package. Kill criteria, stated before the run:
 * a logged init whose yaw differs from the render-view entity's rotation by more than 10 degrees
 * with {@code thirdPersonView == 0} names the defect and its caller; if every logged init matches
 * the entity yaw, the singleton is exonerated and the main frustum is wrong for another reason.</p>
 */
@Mixin(ClippingHelperImpl.class)
public class MixinClippingHelperImpl {
    private static long iris$lastLog;
    private static int iris$anomalies;

    @Inject(method = "init", at = @At("RETURN"))
    private void iris$logInit(CallbackInfo ci) {
        ClippingHelper helper = (ClippingHelper) (Object) this;
        float[] mv = helper.modelviewMatrix;

        // Column-major model-view: the world-space forward vector is -(m[2], m[6], m[10]).
        double dx = -mv[2];
        double dz = -mv[10];
        double length = Math.sqrt(dx * dx + dz * dz);
        float yaw = length < 1.0E-4 ? Float.NaN : (float) Math.toDegrees(Math.atan2(-dx, dz));

        Entity view = Minecraft.getMinecraft().getRenderViewEntity();
        float entityYaw = view == null ? Float.NaN : view.rotationYaw;
        boolean anomaly = !Float.isNaN(yaw) && !Float.isNaN(entityYaw)
                && Math.abs(MathHelper.wrapDegrees(yaw - entityYaw)) > 10.0F;
        long now = System.currentTimeMillis();

        if (anomaly) {
            if (iris$anomalies >= 20) {
                return;
            }

            iris$anomalies++;
        } else if (now - iris$lastLog < 5000L) {
            return;
        }

        iris$lastLog = now;

        String caller = "?";
        StackTraceElement[] stack = new Throwable().getStackTrace();

        for (StackTraceElement frame : stack) {
            String name = frame.getClassName();

            if (name.equals(MixinClippingHelperImpl.class.getName())
                    || name.equals(ClippingHelperImpl.class.getName())
                    || name.equals("net.minecraft.client.renderer.culling.Frustum")) {
                continue;
            }

            caller = name.substring(name.lastIndexOf('.') + 1) + "." + frame.getMethodName();
            break;
        }

        Iris.logger.info("[CLIPINIT] yaw={} entityYaw={} anomaly={} tp={} caller={}",
                yaw, entityYaw, anomaly,
                Minecraft.getMinecraft().gameSettings.thirdPersonView, caller);
    }
}
