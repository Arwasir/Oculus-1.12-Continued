package net.coderbot.iris.gui;

import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Class used to make file dialogs asynchronous.
 * Uses JFileChooser as a fallback since LWJGL 2 does not have tinyfd.
 */
public final class FileDialogUtil {
    private static final ExecutorService FILE_DIALOG_EXECUTOR = Executors.newSingleThreadExecutor();

    private FileDialogUtil() {
    }

    /**
     * Opens an asynchronous file select dialog window.
     *
     * @param dialog      Whether to open a "save" dialog or an "open" dialog
     * @param title       The title of the dialog window
     * @param origin      The path that the window should start at
     * @param filterLabel A label used to describe what file extensions are allowed and their purpose
     * @param filters     The file extension filters used by the dialog, each formatted as {@code "*.extension"}
     * @return a {@link CompletableFuture} which is completed once a file is selected or the dialog is cancelled.
     */
    public static CompletableFuture<Optional<Path>> fileSelectDialog(DialogType dialog, String title, @Nullable Path origin, @Nullable String filterLabel, String... filters) {
        CompletableFuture<Optional<Path>> future = new CompletableFuture<>();

        FILE_DIALOG_EXECUTOR.submit(() -> {
            try {
                // Ensure AWT is initialized on the EDT
                SwingUtilities.invokeAndWait(() -> {
                    try {
                        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception ignored) {
            }

            SwingUtilities.invokeLater(() -> {
                JFileChooser fileChooser = new JFileChooser();

                if (origin != null) {
                    File dir = origin.toAbsolutePath().getParent().toFile();
                    if (dir.exists() && dir.isDirectory()) {
                        fileChooser.setCurrentDirectory(dir);
                    }
                    fileChooser.setSelectedFile(origin.toAbsolutePath().toFile());
                }

                fileChooser.setDialogTitle(title);

                if (filterLabel != null && filters != null && filters.length > 0) {
                    // Build a combined filter pattern
                    StringBuilder pattern = new StringBuilder();
                    for (int i = 0; i < filters.length; i++) {
                        if (i > 0) pattern.append(";");
                        pattern.append(filters[i]);
                    }
                    fileChooser.addChoosableFileFilter(new FileNameExtensionFilter(filterLabel, getExtensions(filters)));
                    fileChooser.setAcceptAllFileFilterUsed(true);
                }

                int result;
                if (dialog == DialogType.SAVE) {
                    result = fileChooser.showSaveDialog(null);
                } else {
                    result = fileChooser.showOpenDialog(null);
                }

                if (result == JFileChooser.APPROVE_OPTION) {
                    File selected = fileChooser.getSelectedFile();
                    future.complete(Optional.of(selected.toPath()));
                } else {
                    future.complete(Optional.empty());
                }
            });
        });

        return future;
    }

    private static String[] getExtensions(String... filters) {
        String[] extensions = new String[filters.length];
        for (int i = 0; i < filters.length; i++) {
            String filter = filters[i];
            // Remove leading "*." or "*"
            if (filter.startsWith("*.")) {
                extensions[i] = filter.substring(2);
            } else if (filter.startsWith("*")) {
                extensions[i] = filter.substring(1);
            } else {
                extensions[i] = filter;
            }
        }
        return extensions;
    }

    public enum DialogType {
        SAVE, OPEN
    }
}
