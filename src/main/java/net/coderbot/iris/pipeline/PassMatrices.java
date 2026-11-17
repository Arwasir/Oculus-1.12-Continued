package net.coderbot.iris.pipeline;

import org.jetbrains.annotations.Nullable;

/**
 * The model-view of the render pass whose chunk draws are currently being issued.
 *
 * <p>Mirrors modern Iris, where the pass hands its pose stack to the chunk shader
 * ({@code IrisChunkShaderInterface#setModelViewMatrix(Matrix4fc)}) instead of the shader asking
 * which pass is active. The 1.12.2 renderer cannot pass it as a call argument — the Sodium port
 * reaches the chunks through {@code RenderGlobal#renderBlockLayer}, a vanilla method with no matrix
 * parameter — so the pass publishes it here for the duration of its chunk draws and clears it
 * afterwards.</p>
 *
 * <p>{@code null} means "no pass has published a matrix", in which case the chunk programs fall
 * back to the camera model-view captured for the gbuffer pass. This is deliberately a per-pass
 * value and not a "are shadows being rendered" flag: the consumer never needs to know which pass
 * it is drawing, only the matrix that pass uses.</p>
 */
public final class PassMatrices {
    @Nullable
    private static float[] modelView;

    private PassMatrices() {
    }

    /**
     * Publishes the model-view for the chunk draws that follow.
     *
     * @param matrix column-major 4x4 matrix, or {@code null} to clear
     */
    public static void setModelView(@Nullable float[] matrix) {
        modelView = matrix != null && matrix.length == 16 ? matrix : null;
    }

    public static void clear() {
        modelView = null;
    }

    /**
     * @return the current pass model-view in column-major order, or {@code null} when the pass did
     *         not publish one (gbuffer and every other pass that draws chunks without an explicit
     *         pose stack of its own)
     */
    @Nullable
    public static float[] getModelView() {
        return modelView;
    }
}
