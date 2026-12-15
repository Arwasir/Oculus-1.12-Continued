package net.coderbot.iris.features;

import net.coderbot.iris.gl.IrisRenderSystem;
import net.minecraft.client.resources.I18n;
import org.apache.commons.lang3.text.WordUtils;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;


public enum FeatureFlags {
    SEPARATE_HARDWARE_SAMPLERS(() -> true, () -> true),
    PER_BUFFER_BLENDING(() -> true, IrisRenderSystem::supportsBufferBlending),
    COMPUTE_SHADERS(() -> true, IrisRenderSystem::supportsCompute),
    ENTITY_TRANSLUCENT(() -> true, () -> true),
    // R-02: four-state shadow.culling (ShadowCullState.REVERSED) is implemented.
    // M-04: shadowcolor0..7 are parsed and allocated when the pack asks for them.
    HIGHER_SHADOWCOLOR(() -> true, () -> true),
    // M-02: image.* parser + GlImage/ImageClearPass + binding by uniform name.
    CUSTOM_IMAGES(() -> true, IrisRenderSystem::supportsImageLoadStore),
    // M-05: at_midBlock.w carries the block light emission byte.
    BLOCK_EMISSION_ATTRIBUTE(() -> true, () -> true),
    // R-02: four-state shadow.culling (ShadowCullState.REVERSED) is implemented.
    REVERSED_CULLING(() -> true, () -> true),
    // M-10: mc_chunkFade is declared by CompatibilityTransformer (const -1.0, no chunk fade in 1.12.2).
    FADE_VARIABLE(() -> true, () -> true),
    UNKNOWN(() -> false, () -> false);

    private final BooleanSupplier irisRequirement;
    private final BooleanSupplier hardwareRequirement;

    FeatureFlags(BooleanSupplier irisRequirement, BooleanSupplier hardwareRequirement) {
        this.irisRequirement = irisRequirement;
        this.hardwareRequirement = hardwareRequirement;
    }

    public static String getInvalidStatus(List<FeatureFlags> invalidFeatureFlags) {
        boolean unsupportedHardware = false, unsupportedIris = false;
        FeatureFlags[] flags = invalidFeatureFlags.toArray(new FeatureFlags[0]);
        for (FeatureFlags flag : flags) {
            unsupportedIris |= !flag.irisRequirement.getAsBoolean();
            unsupportedHardware |= !flag.hardwareRequirement.getAsBoolean();
        }

        if (unsupportedIris) {
            if (unsupportedHardware) {
                return I18n.format("iris.unsupported.irisorpc");
            }

            return I18n.format("iris.unsupported.iris");
        } else if (unsupportedHardware) {
            return I18n.format("iris.unsupported.pc");
        } else {
            return null;
        }
    }

    public static boolean isInvalid(String name) {
        FeatureFlags flag = getValue(name);

        // Unknown names and flags whose requirements are not met are both "invalid" for a pack's
        // required list, matching modern Iris (FeatureFlags.isInvalid).
        return flag == UNKNOWN || !flag.isUsable();
    }

    public static FeatureFlags getValue(String value) {
        if (value == null) {
            return UNKNOWN;
        }

        String normalized = value.toUpperCase(Locale.US);

        if (normalized.equals("TESSELATION_SHADERS")) {
            // Modern Iris getValue fixes the single-L spelling used by some packs.
            normalized = "TESSELLATION_SHADERS";
        }

        try {
            return FeatureFlags.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }

    public String getHumanReadableName() {
        return WordUtils.capitalize(name().replace("_", " ").toLowerCase());
    }

    public boolean isUsable() {
        return irisRequirement.getAsBoolean() && hardwareRequirement.getAsBoolean();
    }
}
