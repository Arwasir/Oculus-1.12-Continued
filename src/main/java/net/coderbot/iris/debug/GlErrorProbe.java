package net.coderbot.iris.debug;

import net.coderbot.iris.Iris;
import org.lwjgl.opengl.GL11;

/**
 * TEMPORARY diagnostic probe (cleanup entry in docs/agent-handoff.md).
 *
 * <p>The 1.12.2 session of 2026-10-24 produced ~236k {@code 1282: Invalid operation} lines, all
 * reported at vanilla's single {@code checkGLError("Post render")} site, i.e. roughly one error per
 * frame. Vanilla's {@code checkGLError} reads exactly one error code per call, so a per-frame error
 * turns into a per-frame log block and tells us nothing about where it was generated.</p>
 *
 * <p>This probe drains every pending error at a stage boundary and reports, with the project-wide
 * 5 s throttle, which boundary caught one. Draining also silences vanilla's flood, so the log stays
 * readable while we localize the source. The tag says what ran <em>before</em> the check, so the
 * first tag that reports a non-zero err is the stage that generated it.</p>
 */
public final class GlErrorProbe {
	// Global throttle: per-program and per-slot throttles have already failed twice in this tree
	// (alternating handles bypass a single slot), so there is exactly one window for all sites.
	private static long lastLogTime = 0L;

	private GlErrorProbe() {
	}

	public static void check(String tag) {
		int err = GL11.glGetError();

		if (err == 0) {
			return;
		}

		int drained = 1;
		int next;

		while ((next = GL11.glGetError()) != 0 && drained < 64) {
			drained++;
		}

		long now = System.currentTimeMillis();

		if (now - lastLogTime < 5000L) {
			return;
		}

		lastLogTime = now;
		Iris.logger.info("[GLCHK] " + tag + " err=" + err + " drained=" + drained);
	}
}
