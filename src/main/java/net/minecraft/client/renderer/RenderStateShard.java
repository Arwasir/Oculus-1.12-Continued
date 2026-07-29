package net.minecraft.client.renderer;

public class RenderStateShard {
    public static final TransparencyStateShard NO_TRANSPARENCY = new TransparencyStateShard("no_transparency", 0);
    public static final TransparencyStateShard TRANSLUCENT_TRANSPARENCY = new TransparencyStateShard("translucent", 1);
    public static final TransparencyStateShard GLINT_TRANSPARENCY = new TransparencyStateShard("glint", 2);
    public static final TransparencyStateShard CRUMBLING_TRANSPARENCY = new TransparencyStateShard("crumbling", 3);
    public static final TransparencyStateShard TRANSLUCENT_MIPMAP_TRANSPARENCY = new TransparencyStateShard("translucent_mipmap", 4);

    protected static TransparencyStateShard transparency(String name, int value) {
        return new TransparencyStateShard(name, value);
    }

    protected final String name;
    protected Runnable setupState;
    protected Runnable clearState;

    protected RenderStateShard(String name, Runnable setupState, Runnable clearState) {
        this.name = name;
        this.setupState = setupState;
        this.clearState = clearState;
    }

    public String toString() {
        return this.name;
    }

    public void setupRenderState() {
        if (setupState != null) setupState.run();
    }

    public void clearRenderState() {
        if (clearState != null) clearState.run();
    }

    public static class TransparencyStateShard {
        private final String name;
        private final int value;

        protected TransparencyStateShard(String name, int value) {
            this.name = name;
            this.value = value;
        }

        public String toString() {
            return this.name;
        }

        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof TransparencyStateShard)) return false;
            TransparencyStateShard that = (TransparencyStateShard) other;
            return this.value == that.value;
        }

        public int hashCode() {
            return this.value;
        }
    }
}
