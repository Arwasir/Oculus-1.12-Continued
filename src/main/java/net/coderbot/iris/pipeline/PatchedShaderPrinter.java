package net.coderbot.iris.pipeline;

import net.coderbot.iris.Iris;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Static class that deals with printing the patched_shader folder.
 */
public class PatchedShaderPrinter {
    public static final boolean prettyPrintShaders = true;
    private static boolean outputLocationCleared = false;
    private static int programCounter = 0;

    public static void resetPrintState() {
        outputLocationCleared = false;
        programCounter = 0;
    }

    /**
     * TEMPORARY PROBE 2026-11-10 (per-pack dump, remove with the hand-NaN slice): the dump used to
     * live in a single {@code patched_shaders} directory that was wiped on every pack load, so the
     * glsl of a pack that was loaded earlier in the session was lost by the time the log was read.
     * Keep one subdirectory per pack so Unbound/Reimagined/Sildur's patched sources can be diffed
     * after a single session.
     */
    private static Path debugOutDir() {
        String pack = Iris.getCurrentPackName();

        if (pack == null || pack.isEmpty()) {
            pack = "(off)";
        }

        pack = pack.replaceAll("[^A-Za-z0-9._-]", "_");

        return Minecraft.getMinecraft().gameDir.toPath().resolve("patched_shaders").resolve(pack);
    }

    public static void debugPatchedShaders(String name, String vertex, String geometry, String fragment) {
        if (prettyPrintShaders) {
            final Path debugOutDir = debugOutDir();
            if (!outputLocationCleared) {
                try {
                    if (Files.exists(debugOutDir)) {
                        try (Stream<Path> stream = Files.list(debugOutDir)) {
                            stream.forEach(path -> {
                                try {
                                    Files.delete(path);
                                } catch (IOException e) {
                                    throw new RuntimeException(e);
                                }
                            });
                        }
                    }

                    Files.createDirectories(debugOutDir);
                } catch (IOException e) {
                    Iris.logger.warn("Failed to initialize debug patched shader source location", e);
                }
                outputLocationCleared = true;
            }

            try {
                programCounter++;
                String prefix = String.format("%03d_", programCounter);
                if (vertex != null) {
                    Files.write(debugOutDir.resolve(prefix + name + ".vsh"), vertex.getBytes(StandardCharsets.UTF_8));
                }
                if (geometry != null) {
                    Files.write(debugOutDir.resolve(prefix + name + ".gsh"), geometry.getBytes(StandardCharsets.UTF_8));
                }
                if (fragment != null) {
                    Files.write(debugOutDir.resolve(prefix + name + ".fsh"), fragment.getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException e) {
                Iris.logger.warn("Failed to write debug patched shader source", e);
            }
        }
    }
}
