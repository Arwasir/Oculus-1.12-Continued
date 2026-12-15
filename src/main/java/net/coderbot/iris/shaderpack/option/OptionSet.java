package net.coderbot.iris.shaderpack.option;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import net.coderbot.iris.Iris;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class OptionSet {
    private final ImmutableMap<String, MergedBooleanOption> booleanGameSettings;
    private final ImmutableMap<String, MergedStringOption> stringGameSettings;
    private final ImmutableList<String> optionOrder;

    private OptionSet(Builder builder) {
        this.booleanGameSettings = ImmutableMap.copyOf(builder.booleanGameSettings);
        this.stringGameSettings = ImmutableMap.copyOf(builder.stringGameSettings);
        this.optionOrder = ImmutableList.copyOf(builder.optionOrder);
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

    /**
     * All option names in pack declaration order (both boolean and string options interleaved).
     */
    public ImmutableList<String> getOptionOrder() {
        return this.optionOrder;
    }

    public boolean isBooleanOption(String name) {
        return booleanGameSettings.containsKey(name);
    }

    public static class Builder {
        private final Map<String, MergedBooleanOption> booleanGameSettings;
        private final Map<String, MergedStringOption> stringGameSettings;
        private final List<String> optionOrder;

        public Builder() {
            // LinkedHashMap keeps the order in which the pack declares options.
            this.booleanGameSettings = new LinkedHashMap<>();
            this.stringGameSettings = new LinkedHashMap<>();
            this.optionOrder = new ArrayList<>();
        }

        public void addAll(OptionSet other) {
            for (String name : other.optionOrder) {
                MergedBooleanOption booleanOption = other.booleanGameSettings.get(name);

                if (booleanOption != null) {
                    addBooleanOption(booleanOption);
                    continue;
                }

                MergedStringOption stringOption = other.stringGameSettings.get(name);

                if (stringOption != null) {
                    addStringOption(stringOption);
                }
            }
        }

        public void addBooleanOption(OptionLocation location, BooleanOption option) {
            addBooleanOption(new MergedBooleanOption(location, option));
        }

        public void addBooleanOption(MergedBooleanOption proposed) {
            BooleanOption option = proposed.getOption();
            String name = option.getName();
            MergedBooleanOption existing = booleanGameSettings.get(name);

            MergedBooleanOption merged;

            if (existing != null) {
                merged = existing.merge(proposed);

                if (merged == null) {
                    // TODO: Warn about ambiguous options better
                    Iris.logger.warn("Ignoring ambiguous boolean option " + name);
                    booleanGameSettings.remove(name);
                    optionOrder.remove(name);
                    return;
                }
            } else {
                merged = proposed;

                if (!optionOrder.contains(name)) {
                    optionOrder.add(name);
                }
            }

            booleanGameSettings.put(name, merged);
        }

        public void addStringOption(OptionLocation location, StringOption option) {
            addStringOption(new MergedStringOption(location, option));
        }

        public void addStringOption(MergedStringOption proposed) {
            StringOption option = proposed.getOption();
            String name = option.getName();
            MergedStringOption existing = stringGameSettings.get(name);

            MergedStringOption merged;

            if (existing != null) {
                merged = existing.merge(proposed);

                if (merged == null) {
                    // TODO: Warn about ambiguous options better
                    Iris.logger.warn("Ignoring ambiguous string option " + name);
                    stringGameSettings.remove(name);
                    optionOrder.remove(name);
                    return;
                }
            } else {
                merged = proposed;

                if (!optionOrder.contains(name)) {
                    optionOrder.add(name);
                }
            }

            stringGameSettings.put(name, merged);
        }

        public OptionSet build() {
            return new OptionSet(this);
        }
    }
}
