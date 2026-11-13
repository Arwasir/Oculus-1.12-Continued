package net.coderbot.iris.shaderpack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Rejects a pack without re-entering the loader while its ZIP is still being read. */
public final class UnsupportedFeaturesException extends IOException {
    private final List<String> featureNames;

    public UnsupportedFeaturesException(List<String> featureNames) {
        super("Unsupported required shader features: " + String.join(", ", featureNames));
        this.featureNames = Collections.unmodifiableList(new ArrayList<>(featureNames));
    }

    public List<String> getFeatureNames() {
        return featureNames;
    }
}
