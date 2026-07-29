package net.coderbot.iris.vendored;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;

public class NativeImage implements AutoCloseable {
    private final BufferedImage image;
    private final int width;
    private final int height;
    private int[] pixels;

    public enum Format {
        RGBA(4), RGB(3);
        private final int components;
        Format(int components) { this.components = components; }
        public int getComponents() { return components; }
    }

    public NativeImage(int width, int height, boolean usestalpha) {
        this(Format.RGBA, width, height, usestalpha);
    }

    public NativeImage(Format format, int width, int height, boolean usestalpha) {
        this.width = width;
        this.height = height;
        this.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        this.pixels = new int[width * height];
    }

    private NativeImage(BufferedImage image) {
        this.image = image;
        this.width = image.getWidth();
        this.height = image.getHeight();
        this.pixels = new int[width * height];
        int[] rgb = image.getRGB(0, 0, width, height, null, 0, width);
        for (int i = 0; i < rgb.length; i++) {
            int argb = rgb[i];
            int a = (argb >> 24) & 0xFF;
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            // Convert ARGB (Java) to ABGR (NativeImage 1.16+ format)
            pixels[i] = (a << 24) | (b << 16) | (g << 8) | r;
        }
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }

    public Format format() { return Format.RGBA; }

    public int getPixelRGBA(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return 0;
        return pixels[y * width + x];
    }

    public void setPixelRGBA(int x, int y, int rgba) {
        if (x < 0 || x >= width || y < 0 || y >= height) return;
        pixels[y * width + x] = rgba;
    }

    // NativeImage 1.16+ ABGR format pixel extraction
    public static int getA(int color) { return (color >> 24) & 0xFF; }
    public static int getR(int color) { return color & 0xFF; }
    public static int getG(int color) { return (color >> 8) & 0xFF; }
    public static int getB(int color) { return (color >> 16) & 0xFF; }

    // Combine channels into ABGR int
    public static int combine(int a, int r, int g, int b) {
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    public void upload(int level, int xoffset, int yoffset, int x, int y, int width, int height, boolean mipmap, boolean blur, boolean anisotropic, boolean clamp) {
        syncPixels();
        org.lwjgl.opengl.GL11.glTexImage2D(
            org.lwjgl.opengl.GL11.GL_TEXTURE_2D, level,
            org.lwjgl.opengl.GL11.GL_RGBA8,
            this.width, this.height, 0,
            org.lwjgl.opengl.GL11.GL_RGBA,
            org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE,
            getByteBuffer()
        );
    }

    public void downloadTexture(int level, boolean convert) {
        org.lwjgl.opengl.GL11.glGetTexImage(
            org.lwjgl.opengl.GL11.GL_TEXTURE_2D, level,
            org.lwjgl.opengl.GL11.GL_RGBA,
            org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE,
            getByteBuffer()
        );
        syncFromBuffer();
    }

    public void writeToFile(File file) throws IOException {
        syncPixels();
        ImageIO.write(image, "png", file);
    }

    public static NativeImage read(InputStream stream) throws IOException {
        BufferedImage bi = ImageIO.read(stream);
        if (bi == null) throw new IOException("Failed to read image");
        return new NativeImage(bi);
    }

    public static NativeImage read(ByteBuffer buffer) {
        try {
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
            BufferedImage bi = ImageIO.read(bais);
            if (bi == null) return null;
            return new NativeImage(bi);
        } catch (Exception e) {
            return null;
        }
    }

    public BufferedImage getBufferedImage() { syncPixels(); return image; }

    public int[] getPixels() { return pixels; }

    private void syncPixels() {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int abgr = pixels[y * width + x];
                int a = (abgr >> 24) & 0xFF;
                int b = (abgr >> 16) & 0xFF;
                int g = (abgr >> 8) & 0xFF;
                int r = abgr & 0xFF;
                int argb = (a << 24) | (r << 16) | (g << 8) | b;
                image.setRGB(x, y, argb);
            }
        }
    }

    private void syncFromBuffer() {
        int[] rgb = image.getRGB(0, 0, width, height, null, 0, width);
        for (int i = 0; i < rgb.length; i++) {
            int argb = rgb[i];
            int a = (argb >> 24) & 0xFF;
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            pixels[i] = (a << 24) | (b << 16) | (g << 8) | r;
        }
    }

    private ByteBuffer getByteBuffer() {
        ByteBuffer buf = ByteBuffer.allocateDirect(width * height * 4);
        for (int i = 0; i < pixels.length; i++) {
            buf.putInt(pixels[i]);
        }
        buf.flip();
        return buf;
    }

    @Override
    public void close() {
    }
}
