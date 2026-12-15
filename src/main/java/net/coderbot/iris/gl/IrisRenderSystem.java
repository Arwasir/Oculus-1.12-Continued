package net.coderbot.iris.gl;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.image.GlImage;
import net.coderbot.iris.mixin.GlStateManagerAccessor;
import net.coderbot.iris.vendored.joml.Vector3i;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.*;
import org.lwjgl.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import org.lwjgl.BufferUtils;

/**
 * This class is responsible for abstracting calls to OpenGL and asserting that calls are run on the render thread.
 */
public class IrisRenderSystem {
    private static DSAAccess dsaState;
    private static boolean hasMultibind;
    private static boolean supportsCompute;

    private static IntBuffer directIntBuffer(int[] data) {
        IntBuffer buf = BufferUtils.createIntBuffer(data.length);
        buf.put(data);
        buf.flip();
        return buf;
    }

    private static FloatBuffer directFloatBuffer(float[] data) {
        FloatBuffer buf = BufferUtils.createFloatBuffer(data.length);
        buf.put(data);
        buf.flip();
        return buf;
    }

    public static void initRenderer() {
        // MC 1.12.2 creates a low GL context (2.1), so OpenGL45/ARB DSA capabilities are unreliable.
        // Use the standard bind-then-operate path (DSAUnsupported) which works on all hardware.
        dsaState = new DSAUnsupported();

        // Log GL context info for debugging shader compatibility issues
        org.lwjgl.opengl.ContextCapabilities caps = GLContext.getCapabilities();
        Iris.logger.info("OpenGL context info:");
        Iris.logger.info("  OpenGL version: " + caps.OpenGL11 + " (1.1), " + caps.OpenGL12 + " (1.2), ...");
        Iris.logger.info("  OpenGL 2.0: " + caps.OpenGL20 + ", 2.1: " + caps.OpenGL21);
        Iris.logger.info("  OpenGL 3.0: " + caps.OpenGL30 + ", 3.1: " + caps.OpenGL31 + ", 3.2: " + caps.OpenGL32);
        Iris.logger.info("  OpenGL 3.3: " + caps.OpenGL33 + ", 4.0: " + caps.OpenGL40);
        Iris.logger.info("  OpenGL 4.1: " + caps.OpenGL41 + ", 4.2: " + caps.OpenGL42 + ", 4.3: " + caps.OpenGL43);
        Iris.logger.info("  OpenGL 4.4: " + caps.OpenGL44 + ", 4.5: " + caps.OpenGL45);
        Iris.logger.info("  GLSL version string: " + org.lwjgl.opengl.GL11.glGetString(GL11.GL_VERSION));
        Iris.logger.info("  GLSL shading language: " + org.lwjgl.opengl.GL11.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION));
        Iris.logger.info("  Renderer: " + org.lwjgl.opengl.GL11.glGetString(GL11.GL_RENDERER));
        Iris.logger.info("  Using standard GL path (DSA not available on MC 1.12.2 context).");

        hasMultibind = caps.OpenGL45 || caps.GL_ARB_multi_bind;

        supportsCompute = supportsCompute();
    }

    public static void getIntegerv(int pname, int[] params) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glGetInteger(pname, directIntBuffer(params));
    }

    public static void getFloatv(int pname, float[] params) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glGetFloat(pname, directFloatBuffer(params));
    }

    public static void generateMipmaps(int texture, int mipmapTarget) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.generateMipmaps(texture, mipmapTarget);
    }

    public static void bindAttributeLocation(int program, int index, CharSequence name) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glBindAttribLocation(program, index, name);
    }

    public static void texImage2D(int texture, int target, int level, int internalformat, int width, int height, int border, int format, int type, @Nullable ByteBuffer pixels) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        bindTextureForSetup(target, texture);
        GL11.glTexImage2D(target, level, internalformat, width, height, border, format, type, pixels);
    }

    public static void texImage1D(int texture, int target, int level, int internalformat, int width, int border, int format, int type, @Nullable ByteBuffer pixels) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        bindTextureForSetup(target, texture);
        GL11.glTexImage1D(target, level, internalformat, width, border, format, type, pixels);
    }

    public static void texImage3D(int texture, int target, int level, int internalformat, int width, int height, int depth, int border, int format, int type, @Nullable ByteBuffer pixels) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        bindTextureForSetup(target, texture);
        GL12.glTexImage3D(target, level, internalformat, width, height, depth, border, format, type, pixels);
    }

    public static void bindTextureForSetup(int target, int texture) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        if (target == GL11.GL_TEXTURE_2D) {
            GlStateManager.bindTexture(texture);
        } else {
            GL11.glBindTexture(target, texture);
        }
    }

    public static boolean supportsClearTexture() {
        org.lwjgl.opengl.ContextCapabilities caps = GLContext.getCapabilities();
        return caps.OpenGL44 || caps.GL_ARB_clear_texture;
    }

    public static void clearTexImage(int texture, int level, int format, int type, @Nullable ByteBuffer data) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        org.lwjgl.opengl.ContextCapabilities caps = GLContext.getCapabilities();
        if (caps.OpenGL44) {
            GL44.glClearTexImage(texture, level, format, type, data);
        } else if (caps.GL_ARB_clear_texture) {
            ARBClearTexture.glClearTexImage(texture, level, format, type, data);
        }
    }

    public static void uniformMatrix4fv(int location, boolean transpose, FloatBuffer matrix) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniformMatrix4(location, transpose, matrix);
    }

    public static void copyTexImage2D(int target, int level, int internalFormat, int x, int y, int width, int height, int border) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glCopyTexImage2D(target, level, internalFormat, x, y, width, height, border);
    }

    public static void uniform1f(int location, float v0) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform1f(location, v0);
    }

    public static void uniform1i(int location, int v0) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform1i(location, v0);
    }

    public static void uniform2f(int location, float v0, float v1) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform2f(location, v0, v1);
    }

    public static void uniform2i(int location, int v0, int v1) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform2i(location, v0, v1);
    }

    public static void uniform3f(int location, float v0, float v1, float v2) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform3f(location, v0, v1, v2);
    }

    public static void uniform3i(int location, int v0, int v1, int v2) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform3i(location, v0, v1, v2);
    }

    public static void uniform4f(int location, float v0, float v1, float v2, float v3) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform4f(location, v0, v1, v2, v3);
    }

    public static void uniform4i(int location, int v0, int v1, int v2, int v3) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform4i(location, v0, v1, v2, v3);
    }

    public static int getAttribLocation(int programId, String name) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetAttribLocation(programId, name);
    }

    public static int getUniformLocation(int programId, String name) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetUniformLocation(programId, name);
    }

    public static void texParameteriv(int texture, int target, int pname, int[] params) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.texParameteriv(texture, target, pname, params);
    }

    public static void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height) {
        dsaState.copyTexSubImage2D(destTexture, target, i, i1, i2, i3, i4, width, height);
    }

    public static void texParameteri(int texture, int target, int pname, int param) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.texParameteri(texture, target, pname, param);
    }

    public static void texParameterf(int texture, int target, int pname, float param) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.texParameterf(texture, target, pname, param);
    }

    public static String getProgramInfoLog(int program) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetProgramInfoLog(program, GL20.GL_INFO_LOG_LENGTH);
    }

    public static String getShaderInfoLog(int shader) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetShaderInfoLog(shader, GL20.GL_INFO_LOG_LENGTH);
    }

    public static void drawBuffers(int framebuffer, int[] buffers) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.drawBuffers(framebuffer, buffers);
    }

    public static void readBuffer(int framebuffer, int buffer) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.readBuffer(framebuffer, buffer);
    }

    private static IntBuffer singleton(int val){
        return directIntBuffer(new int[]{val});
    }

    public static String getActiveUniform(int program, int index, IntBuffer size, IntBuffer type, ByteBuffer name) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        // LWJGL 2: `length` is a required out-parameter. Passing null leaves the name buffer's
        // position at 0, so deriving the string length from the buffer produced "" for every
        // uniform and silently disabled ProgramUniforms.buildUniforms()'s unsupported-uniform
        // scan. Query the real length (including the NUL terminator) instead.
        IntBuffer length = org.lwjgl.BufferUtils.createIntBuffer(1);
        name.clear();
        GL20.glGetActiveUniform(program, index, length, size, type, name);
        int len = Math.min(length.get(0), name.capacity());
        byte[] bytes = new byte[Math.max(len, 0)];
        name.clear();
        name.get(bytes);
        return new String(bytes, java.nio.charset.StandardCharsets.US_ASCII).trim();
    }

    public static void readPixels(int x, int y, int width, int height, int format, int type, float[] pixels) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        // NB: directFloatBuffer() copies the array into a fresh direct buffer, so glReadPixels would
        // write into that buffer and the caller's array would never be updated. Copy the result back.
        FloatBuffer buf = directFloatBuffer(pixels);
        GL11.glReadPixels(x, y, width, height, format, type, buf);
        buf.rewind();
        buf.get(pixels);
    }

    public static void bufferData(int target, float[] data, int usage) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL15.glBufferData(target, directFloatBuffer(data), usage);
    }

    public static int bufferStorage(int target, float[] data, int usage) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return dsaState.bufferStorage(target, data, usage);
    }

    public static void vertexAttrib4f(int index, float v0, float v1, float v2, float v3) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glVertexAttrib4f(index, v0, v1, v2, v3);
    }

    public static void detachShader(int program, int shader) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glDetachShader(program, shader);
    }

    public static void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels) {
        dsaState.framebufferTexture2D(fb, fbtarget, attachment, target, texture, levels);
    }

    public static int getTexParameteri(int texture, int target, int pname) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return dsaState.getTexParameteri(texture, target, pname);
    }

    public static void bindImageTexture(int unit, int texture, int level, boolean layered, int layer, int access, int format) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        if (GLContext.getCapabilities().OpenGL42) {
            GL42.glBindImageTexture(unit, texture, level, layered, layer, access, format);
        } else {
            EXTShaderImageLoadStore.glBindImageTextureEXT(unit, texture, level, layered, layer, access, format);
        }
    }

    public static int getMaxImageUnits() {
        if (GLContext.getCapabilities().OpenGL42) {
            return GlStateManager.glGetInteger(GL42.GL_MAX_IMAGE_UNITS);
        } else if (GLContext.getCapabilities().GL_EXT_shader_image_load_store) {
            return GlStateManager.glGetInteger(EXTShaderImageLoadStore.GL_MAX_IMAGE_UNITS_EXT);
        } else {
            return 0;
        }
    }

    public static void getProgramiv(int program, int value, int[] storage) {
        GL20.glGetProgram(program, value, directIntBuffer(storage));
    }

    public static void dispatchCompute(int workX, int workY, int workZ) {
        GL43.glDispatchCompute(workX, workY, workZ);
    }

    public static void dispatchCompute(Vector3i workGroups) {
        GL43.glDispatchCompute(workGroups.x, workGroups.y, workGroups.z);
    }

    public static void memoryBarrier(int barriers) {
        if (supportsCompute) {
            GL42.glMemoryBarrier(barriers);
        }
    }

    public static boolean supportsBufferBlending() {
        return GLContext.getCapabilities().GL_ARB_draw_buffers_blend || GLContext.getCapabilities().OpenGL40;
    }

    public static boolean supportsImageLoadStore() {
        // Mirrors modern Iris (IrisRenderSystem.supportsImageLoadStore): image load/store is core
        // in OpenGL 4.2 or available through ARB_shader_image_load_store (GL 4.2+ context here).
        return GLContext.getCapabilities().OpenGL42 || GLContext.getCapabilities().GL_ARB_shader_image_load_store;
    }

    public static void disableBufferBlend(int buffer) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL30.glDisablei(GL11.GL_BLEND, buffer);
    }

    public static void enableBufferBlend(int buffer) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL30.glEnablei(GL11.GL_BLEND, buffer);
    }

    public static void blendFuncSeparatei(int buffer, int srcRGB, int dstRGB, int srcAlpha, int dstAlpha) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL40.glBlendFuncSeparatei(buffer, srcRGB, dstRGB, srcAlpha, dstAlpha);
    }

    public static void bindTextureToUnit(int unit, int texture) {
        int imageTarget = GlImage.getTargetOfTexture(texture);
        if (imageTarget != 0 && imageTarget != GL11.GL_TEXTURE_2D) {
            // Custom 1D/3D images: SamplerBinding only knows the 2D path, so bind the right target here.
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glBindTexture(imageTarget, texture);
            return;
        }

        if (dsaState != null) {
            dsaState.bindTextureToUnit(unit, texture);
        } else {
            // initRenderer() has not run yet (early boot, before GlStateManager.initRenderer is called),
            // so fall back to the classic bind path that does not need DSA state.
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager.bindTexture(texture);
        }
    }

    // These functions are deprecated and unavailable in the core profile.

    @Deprecated
    public static void setupProjectionMatrix(float[] matrix) {
        //// RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GL11.glLoadMatrix(directFloatBuffer(matrix));
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    @Deprecated
    public static void restoreProjectionMatrix() {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    public static void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter) {
        dsaState.blitFramebuffer(source, dest, offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
    }

    public static int createFramebuffer() {
        return dsaState.createFramebuffer();
    }

    public static int createTexture(int target) {
        return dsaState.createTexture(target);
    }

    // TODO: Proper notification of compute support
    public static boolean supportsCompute() {
        return true;
    }

    public interface DSAAccess {
        void generateMipmaps(int texture, int target);

        void texParameteri(int texture, int target, int pname, int param);

        void texParameterf(int texture, int target, int pname, float param);

        void texParameteriv(int texture, int target, int pname, int[] params);

        void readBuffer(int framebuffer, int buffer);

        void drawBuffers(int framebuffer, int[] buffers);

        int getTexParameteri(int texture, int target, int pname);

        void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height);

        void bindTextureToUnit(int unit, int texture);

        int bufferStorage(int target, float[] data, int usage);

        void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter);

        void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels);

        int createFramebuffer();

        int createTexture(int target);
    }

    public static class DSACore extends DSAARB {

    }

    public static class DSAARB extends DSAUnsupported {

        @Override
        public void generateMipmaps(int texture, int target) {
            ARBDirectStateAccess.glGenerateTextureMipmap(texture);
        }

        @Override
        public void texParameteri(int texture, int target, int pname, int param) {
            ARBDirectStateAccess.glTextureParameteri(texture, pname, param);
        }

        @Override
        public void texParameterf(int texture, int target, int pname, float param) {
            ARBDirectStateAccess.glTextureParameterf(texture, pname, param);
        }

        @Override
        public void texParameteriv(int texture, int target, int pname, int[] params) {
            ARBDirectStateAccess.glTextureParameter(texture, pname, directIntBuffer(params));
        }

        @Override
        public void readBuffer(int framebuffer, int buffer) {
            ARBDirectStateAccess.glNamedFramebufferReadBuffer(framebuffer, buffer);
        }

        @Override
        public void drawBuffers(int framebuffer, int[] buffers) {
            ARBDirectStateAccess.glNamedFramebufferDrawBuffers(framebuffer, directIntBuffer(buffers));
        }

        @Override
        public int getTexParameteri(int texture, int target, int pname) {
            return ARBDirectStateAccess.glGetTextureParameteri(texture, pname);
        }

        @Override
        public void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height) {
            ARBDirectStateAccess.glCopyTextureSubImage2D(destTexture, i, i1, i2, i3, i4, width, height);
        }

        @Override
        public void bindTextureToUnit(int unit, int texture) {
            if (texture == 0) {
                super.bindTextureToUnit(unit, texture);
            } else {
                ARBDirectStateAccess.glBindTextureUnit(unit, texture);

                // Manually fix GLStateManager bindings...
                GlStateManagerAccessor.getTEXTURES()[unit].textureName = texture;
            }
        }

        @Override
        public int bufferStorage(int target, float[] data, int usage) {
            int buffer = GL45.glCreateBuffers();
            GL45.glNamedBufferData(buffer, directFloatBuffer(data), usage);
            return buffer;
        }

        @Override
        public void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter) {
            ARBDirectStateAccess.glBlitNamedFramebuffer(source, dest, offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
        }

        @Override
        public void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels) {
            ARBDirectStateAccess.glNamedFramebufferTexture(fb, attachment, texture, levels);
        }

        @Override
        public int createFramebuffer() {
            return ARBDirectStateAccess.glCreateFramebuffers();
        }

        @Override
        public int createTexture(int target) {
            return ARBDirectStateAccess.glCreateTextures(target);
        }
    }

	/*
	public static void bindTextures(int startingTexture, int[] bindings) {
		if (hasMultibind) {
			ARBMultiBind.glBindTextures(startingTexture, bindings);
		} else if (dsaState != DSAState.NONE) {
			for (int binding : bindings) {
				ARBDirectStateAccess.glBindTextureUnit(startingTexture, binding);
				startingTexture++;
			}
		} else {
			for (int binding : bindings) {
				GlStateManager.setActiveTexture(startingTexture);
				GlStateManager.bindTexture(binding);
				startingTexture++;
			}
		}
	}
	 */

    public static class DSAUnsupported implements DSAAccess {
        @Override
        public void generateMipmaps(int texture, int target) {
            GlStateManager.bindTexture(texture);
            GL30.glGenerateMipmap(target);
        }

        @Override
        public void texParameteri(int texture, int target, int pname, int param) {
            GlStateManager.bindTexture(texture);
            GL30.glTexParameterIi(target, pname, param);
        }

        @Override
        public void texParameterf(int texture, int target, int pname, float param) {
            GlStateManager.bindTexture(texture);
            GL11.glTexParameterf(target, pname, param);
        }

        @Override
        public void texParameteriv(int texture, int target, int pname, int[] params) {
            GlStateManager.bindTexture(texture);
            GL11.glTexParameter(target, pname, directIntBuffer(params));
        }

        @Override
        public void readBuffer(int framebuffer, int buffer) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL11.glReadBuffer(buffer);
        }

        @Override
        public void drawBuffers(int framebuffer, int[] buffers) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL20.glDrawBuffers(directIntBuffer(buffers));
        }

        @Override
        public int getTexParameteri(int texture, int target, int pname) {
            GlStateManager.bindTexture(texture);
            return GL11.glGetTexParameteri(target, pname);
        }

        @Override
        public void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height) {
            int previous = GlStateManagerAccessor.getTEXTURES()[GlStateManagerAccessor.getActiveTexture()].textureName;
            GlStateManager.bindTexture(destTexture);
            GL11.glCopyTexSubImage2D(target, i, i1, i2, i3, i4, width, height);
            GlStateManager.bindTexture(previous);
        }

        @Override
        public void bindTextureToUnit(int unit, int texture) {
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager.bindTexture(texture);
        }

        @Override
        public int bufferStorage(int target, float[] data, int usage) {
            int buffer = OpenGlHelper.glGenBuffers();
            OpenGlHelper.glBindBuffer(target, buffer);
            bufferData(target, data, usage);
            OpenGlHelper.glBindBuffer(target, 0);

            return buffer;
        }

        @Override
        public void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, dest);
            GL30.glBlitFramebuffer(offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
        }

        @Override
        public void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels) {
            OpenGlHelper.glBindFramebuffer(fbtarget, fb);
            GL30.glFramebufferTexture2D(fbtarget, attachment, target, texture, levels);
        }

        @Override
        public int createFramebuffer() {
            int framebuffer = OpenGlHelper.glGenFramebuffers();
            OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            return framebuffer;
        }

        @Override
        public int createTexture(int target) {
            int texture = GlStateManager.generateTexture();
            bindTextureForSetup(target, texture);
            return texture;
        }
    }
}
