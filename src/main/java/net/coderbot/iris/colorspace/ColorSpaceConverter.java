package net.coderbot.iris.colorspace;

public interface ColorSpaceConverter {
    void rebuildProgram(int width, int height, ColorSpace colorSpace);

    void process(int target);

    /**
     * Release all GL resources owned by this converter.
     * Called during pipeline destruction to prevent leaks across shader reloads.
     * Restored 2026-09-27 (R5): dropped from the tree before the b2e622b73 snapshot.
     */
    default void destroy() {
        // Default no-op for converters that don't own resources.
    }
}