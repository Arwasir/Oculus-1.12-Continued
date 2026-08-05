package net.coderbot.iris.gl;

public abstract class GlResource {
    private final int id;
    private boolean isValid;

    protected GlResource(int id) {
        this.id = id;
        isValid = true;
    }

    public final void destroy() {
        // Idempotent: the same Program/Pass object can be registered in several ProgramTable cells
        // (cachedPasses by (ProgramId, InputAvailability)), so destroy() may be invoked multiple times.
        // Iris 1.16.5 tolerated the resulting double glDelete*; with the assertValid() safety net it
        // became a crash, so guard the first destroy only.
        if (!isValid) {
            return;
        }

        destroyInternal();
        isValid = false;
    }

    protected abstract void destroyInternal();

    protected void assertValid() {
        if (!isValid) {
            throw new IllegalStateException("Tried to use a destroyed GlResource");
        }
    }

    protected int getGlId() {
        assertValid();

        return id;
    }
}
