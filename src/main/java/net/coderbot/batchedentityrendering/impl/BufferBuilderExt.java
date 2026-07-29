package net.coderbot.batchedentityrendering.impl;

import net.minecraft.client.renderer.BufferBuilder;

import net.coderbot.iris.vendored.DrawState;

import java.nio.ByteBuffer;

public interface BufferBuilderExt {
    void setupBufferSlice(ByteBuffer buffer, DrawState drawState);

    void teardownBufferSlice();

    void splitStrip();
}
