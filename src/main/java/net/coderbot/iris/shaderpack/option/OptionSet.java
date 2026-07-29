package net.coderbot.iris.shaderpack.option;

import com.google.common.collect.ImmutableMap;
import net.coderbot.iris.Iris;

import java.util.HashMap;
import java.util.Map;

public class OptionSet {
    private final ImmutableMap<String, MergedBooleanOption> booleanGameSettings;
    private final ImmutableMap<String, MergedStringOption> stringGameSettings;

    private OptionSet(Builder builder) {
        this.booleanGameSettings = ImmutableMap.copyOf(builder.booleanGameSettings);
        this.stringGameSettings = ImmutableMap.copyOf(builder.stringGameSettings);
    }

    public static Builder builder() {
        return new Builder();
    }

    public ImmutableMap<String, MergedBooleanOption> getBooleanOptions() {
        return this.booleanGameSettings;
    }

    public ImmutableMap<String, MergedStringOption> getStringOptions() {
        return this.stringGameSettings;
    }

    public boolean isBooleanOption(String name) {
        return booleanGameSettings.containsKey(name);
    }

    public static class Builder {
        private final Map<String, MergedBooleanOption> booleanGameSettings;
        private final Map<String, MergedStringOption> stringGameSettings;

        public Builder() {
            this.booleanGameSettings = new HashMap<>();
            this.stringGameSettings = new HashMap<>();
        }

        public void addAll(OptionSet other) {
            if (this.booleanGameSettings.isEmpty()) {
                this.booleanGameSettings.putAll(other.booleanGameSettings);
            } else {
                other.booleanGameSettings.values().forEach(this::addBooleanOption);
            }

            if (this.stringGameSettings.isEmpty()) {
                this.stringGameSettings.putAll(other.stringGameSettings);
            } else {
                other.stringGameSettings.values().forEach(this::addStringOption);
            }
        }

        public void addBooleanOption(OptionLocation location, BooleanOption option) {
            addBooleanOption(new MergedBooleanOption(location, option));
        }

        public void addBooleanOption(MergedBooleanOption proposed) {
            BooleanOption option = proposed.getOption();
            MergedBooleanOption existing = booleanGameSettings.get(option.getName());

            MergedBooleanOption merged;

            if (existing != null) {
                merged = existing.merge(proposed);

                if (merged == null) {
                    // TODO: Warn about ambiguous options better
                    Iris.logger.warn("Ignoring ambiguous boolean option " + option.getName());
                    booleanGameSettings.remove(option.getName());
                    return;
                }
            } else {
                merged = proposed;
            }

            booleanGameSettings.put(option.getName(), merged);
        }

        public void addStringOption(OptionLocation location, StringOption option) {
            addStringOption(new MergedStringOption(location, option));
        }

        public void addStringOption(MergedStringOption proposed) {
            StringOption option = proposed.getOption();
            MergedStringOption existing = stringGameSettings.get(option.getName());

            MergedStringOption merged;

            if (existing != null) {
                merged = existing.merge(proposed);

                if (merged == null) {
                    // TODO: Warn about ambiguous options better
                    Iris.logger.warn("Ignoring ambiguous string option " + option.getName());
                    stringGameSettings.remove(option.getName());
                    return;
                }
            } else {
                merged = proposed;
            }

            stringGameSettings.put(option.getName(), merged);
        }

        public OptionSet build() {
            return new OptionSet(this);
        }
    }
}
