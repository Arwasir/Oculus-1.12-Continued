package net.coderbot.iris.colorspace;

public interface ColorSpaceConverter {
    void rebuildProgram(int width, int height, ColorSpace colorSpace);

    void process(int target);

    /**
     * Release all GL resources owned by this converter.
     * Called during pipeline destruction to prevent leaks across shader reloads.
     */
    default void destroy() {
        // Default no-op for converters that don't own resources.
    }
}