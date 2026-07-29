package net.minecraft.client.renderer;

import java.util.Map;
import java.util.Collections;

public class OutlineBufferSource extends MultiBufferSource.BufferSource {
    public OutlineBufferSource(BufferBuilder builder) {
        super(builder, Collections.emptyMap());
    }

    public OutlineBufferSource(MultiBufferSource source) {
        super(new BufferBuilder(0), Collections.emptyMap());
    }
}
