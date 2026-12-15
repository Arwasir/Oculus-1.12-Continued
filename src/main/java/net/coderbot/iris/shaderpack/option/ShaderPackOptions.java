package net.coderbot.iris.shaderpack.option;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import net.coderbot.iris.Iris;
import net.coderbot.iris.features.FeatureFlags;
import net.coderbot.iris.shaderpack.include.AbsolutePackPath;
import net.coderbot.iris.shaderpack.include.IncludeGraph;
import net.coderbot.iris.shaderpack.option.values.MutableOptionValues;
import net.coderbot.iris.shaderpack.option.values.OptionValues;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A helper class that dispatches all the heavy lifting needed to discover, merge, and apply shader pack options to
 * an existing {@link IncludeGraph}.
 */
public class ShaderPackOptions {
    private final OptionSet optionSet;
    private final OptionValues optionValues;
    private final IncludeGraph includes;

    public ShaderPackOptions(IncludeGraph graph, Map<String, String> changedConfigs) {
        Map<AbsolutePackPath, OptionAnnotatedSource> allAnnotations = new LinkedHashMap<>();
        OptionSet.Builder setBuilder = OptionSet.builder();
        Set<String> gatedOptions = new HashSet<>();

        graph.computeWeaklyConnectedComponents().forEach(subgraph -> {
            ImmutableMap.Builder<AbsolutePackPath, OptionAnnotatedSource> annotationBuilder = ImmutableMap.builder();
            Set<String> referencedBooleanDefines = new HashSet<>();

            subgraph.getNodes().forEach((path, node) -> {
                OptionAnnotatedSource annotatedSource = new OptionAnnotatedSource(node.getLines());
                annotationBuilder.put(path, annotatedSource);
                referencedBooleanDefines.addAll(annotatedSource.getBooleanDefineReferences().keySet());

                for (int index : findUnsupportedFeatureBranchLines(node.getLines())) {
                    String name = declaredOptionName(node.getLines().get(index));

                    if (name != null) {
                        gatedOptions.add(name);
                    }
                }
            });

            ImmutableMap<AbsolutePackPath, OptionAnnotatedSource> annotations = annotationBuilder.build();
            Set<String> referencedBooleanDefinesU = Collections.unmodifiableSet(referencedBooleanDefines);

            annotations.forEach((path, annotatedSource) -> {
                OptionSet set = annotatedSource.getOptionSet(path, referencedBooleanDefinesU);
                setBuilder.addAll(set);
            });

            allAnnotations.putAll(annotations);
        });

        this.optionSet = setBuilder.build();

        // The option itself stays registered so the pack's menu layout keeps resolving it (a
        // missing option makes OptionMenuElement.create throw and the whole pack fail to load).
        // Only the stored user value is discarded, which leaves the option at the default the
        // pack declares in its live branch.
        Map<String, String> effectiveConfigs = changedConfigs;

        if (!gatedOptions.isEmpty()) {
            effectiveConfigs = new HashMap<>(changedConfigs);

            for (String name : gatedOptions) {
                if (effectiveConfigs.remove(name) != null) {
                    Iris.logger.info("[OPTION-GATE] ignoring stored value for {}: its declaration is inside a branch gated by a feature this port does not support", name);
                }
            }
        }

        this.optionValues = new MutableOptionValues(optionSet, effectiveConfigs);

        this.includes = graph.map(path -> allAnnotations.get(path).asTransform(optionValues));
    }

    public OptionSet getOptionSet() {
        return optionSet;
    }

    public OptionValues getOptionValues() {
        return optionValues;
    }

    public IncludeGraph getIncludes() {
        return includes;
    }

    private static final Pattern FEATURE_DEFINE = Pattern.compile("IRIS_FEATURE_[A-Za-z0-9_]+");
    private static final Pattern DEFINE_OPTION = Pattern.compile("^#define\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern CONST_OPTION = Pattern.compile("^const\\s+(?:int|float|bool)\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*=");

    /**
     * Port-specific rule that neither Iris 1.16.5 nor modern Oculus needs: finds the lines that
     * sit in a preprocessor branch which is definitely dead because the branch tests a feature
     * this port does not support.
     *
     * <p>Why this exists: Complementary 5.x puts its whole colored-lighting block behind
     * {@code #if defined IRIS_FEATURE_CUSTOM_IMAGES && SHADOW_QUALITY > -1} in
     * {@code lib/common.glsl}, and gates the shadowcomp compute program on the option value in
     * {@code shaders.properties} ({@code #if COLORED_LIGHTING == 0}). This port does not support
     * custom images, so the block is dead and {@code COLORED_LIGHTING} compiles to the pack's own
     * fallback 0 from the {@code #else} branch. Without this rule the stored user value (384)
     * still reached the properties preprocessor, {@code #if COLORED_LIGHTING == 0} was false,
     * shadowcomp stayed enabled, and it failed to compile against the undeclared
     * {@code voxel_sampler} uniform. The whole pipeline then fell back to vanilla
     * (in-client log 2026-11-12 19:23-19:25, `Failed to compile COMPUTE shader for program
     * shadowcomp.csh`, `ShaderPackOptions`). Ignoring the stored value keeps the option itself
     * registered (the pack's menu layout references it) while leaving it at the default declared
     * in the live branch, so shaders.properties and the GLSL agree on the pack's own fallback 0.
     *
     * <p>The analysis is deliberately conservative: only single-feature conditions without
     * {@code ||} and without negation are treated as definitely dead. Anything it cannot decide
     * is left enabled, so a pack option is never lost because of a guess. The caller extracts the
     * option names declared on these lines ({@link #declaredOptionName}) and discards only the
     * stored user values for them.
     */
    private static Set<Integer> findUnsupportedFeatureBranchLines(ImmutableList<String> lines) {
        Set<Integer> disabled = new HashSet<>();
        Deque<Branch> branches = new ArrayDeque<>();

        for (int index = 0; index < lines.size(); index++) {
            if (isInsideDeadBranch(branches)) {
                disabled.add(index);
            }

            String line = lines.get(index).trim();

            if (!line.startsWith("#")) {
                continue;
            }

            String directive = line.substring(1).trim();

            if (directive.startsWith("ifdef") || directive.startsWith("ifndef")) {
                boolean isIfdef = directive.startsWith("ifdef");
                String name = directive.substring((isIfdef ? "ifdef" : "ifndef").length()).trim();
                boolean featureUnsupported = isUnsupportedFeature(name);

                // "#ifdef FEATURE" is false when the feature is unsupported, so the #else branch
                // is live; "#ifndef FEATURE" is true, so the #else branch is dead.
                branches.push(new Branch(
                        isIfdef ? featureUnsupported : false,
                        isIfdef ? false : featureUnsupported));
            } else if (directive.startsWith("if")) {
                branches.push(classifyIf(directive.substring("if".length())));
            } else if (directive.startsWith("elif")) {
                if (!branches.isEmpty()) {
                    // A different condition than the original #if: treat as undecidable.
                    branches.peek().dead = false;
                    branches.peek().elseDead = false;
                }
            } else if (directive.startsWith("else")) {
                if (!branches.isEmpty()) {
                    branches.peek().dead = branches.peek().elseDead;
                }
            } else if (directive.startsWith("endif")) {
                if (!branches.isEmpty()) {
                    branches.pop();
                }
            }
        }

        return disabled;
    }

    private static Branch classifyIf(String expression) {
        if (expression.contains("||")) {
            // "false || x" is not definitely false.
            return new Branch(false, false);
        }

        Matcher matcher = FEATURE_DEFINE.matcher(expression);

        while (matcher.find()) {
            if (!isUnsupportedFeature(matcher.group())) {
                continue;
            }

            String prefix = expression.substring(0, matcher.start()).trim();
            boolean negated = prefix.endsWith("!") || prefix.endsWith("!defined")
                    || prefix.endsWith("!defined(");

            if (negated) {
                // "!defined FEATURE" is true, so the #else branch cannot be the live one.
                return new Branch(false, false);
            }

            // "defined FEATURE && ..." is false, so only the #else branch is live.
            return new Branch(true, false);
        }

        return new Branch(false, false);
    }

    private static boolean isUnsupportedFeature(String name) {
        if (!name.startsWith("IRIS_FEATURE_")) {
            return false;
        }

        return FeatureFlags.isInvalid(name.substring("IRIS_FEATURE_".length()));
    }

    private static String declaredOptionName(String line) {
        String trimmed = line.trim();

        Matcher define = DEFINE_OPTION.matcher(trimmed);

        if (define.find()) {
            return define.group(1);
        }

        Matcher constant = CONST_OPTION.matcher(trimmed);

        if (constant.find()) {
            return constant.group(1);
        }

        return null;
    }

    private static boolean isInsideDeadBranch(Deque<Branch> branches) {
        for (Branch branch : branches) {
            if (branch.dead) {
                return true;
            }
        }

        return false;
    }

    private static final class Branch {
        private boolean dead;
        private boolean elseDead;

        private Branch(boolean dead, boolean elseDead) {
            this.dead = dead;
            this.elseDead = elseDead;
        }
    }
}
