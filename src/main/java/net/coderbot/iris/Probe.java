package net.coderbot.iris;

import java.util.HashMap;
import java.util.Map;

// TEMPORARY: instrumentation probe for diagnosing "no terrain visible" (Option A, stubs kept).
// Remove this class and every net.coderbot.iris.Probe.log(...) call once the bug is identified.
public class Probe {
    private static final Map<String, Long> LAST = new HashMap<>();
    private static final long WINDOW_MS = 5000;

    public static void log(String tag, String msg) {
        long now = System.currentTimeMillis();
        Long last = LAST.get(tag);
        if (last != null && (now - last) < WINDOW_MS) {
            return;
        }
        LAST.put(tag, now);
        System.out.println("[" + tag + "] " + msg);
    }
}
