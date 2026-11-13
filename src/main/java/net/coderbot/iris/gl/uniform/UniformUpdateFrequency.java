package net.coderbot.iris.gl.uniform;

public enum UniformUpdateFrequency {
    ONCE,
    PER_TICK,
    PER_FRAME,
    /**
     * Custom uniforms are updated once per frame by {@code CustomUniforms.update()}, not by the
     * per-program uniform update pass, so this frequency is never scheduled by ProgramUniforms.
     */
    CUSTOM
}
