package net.coderbot.iris;

import net.minecraft.crash.ICrashReportDetail;

/**
 * Crash report detail that reports the current shaderpack and its profile.
 *
 * <p>This lives outside the {@code net.coderbot.iris.mixin} package on purpose: an anonymous inner
 * class declared inside a mixin class ends up in the mixin package, where MixinBooter's class
 * handling refuses to load it (IllegalClassLoadError) when the crash report serializes its
 * details.</p>
 */
public class ShaderpackDetail implements ICrashReportDetail<String> {
    @Override
    public String call() throws Exception {
        StringBuilder sb = new StringBuilder(Iris.getCurrentPackName() + (Iris.isFallback() ? " (fallback)" : ""));
        Iris.getCurrentPack().ifPresent(pack -> {
            sb.append("\n\t\t");
            sb.append(pack.getProfileInfo());
        });
        return sb.toString();
    }
}
