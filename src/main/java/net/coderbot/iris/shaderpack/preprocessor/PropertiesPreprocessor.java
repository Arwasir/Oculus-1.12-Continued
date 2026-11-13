package net.coderbot.iris.shaderpack.preprocessor;

import net.coderbot.iris.Iris;
import net.coderbot.iris.shaderpack.StringPair;
import net.coderbot.iris.shaderpack.option.ShaderPackOptions;
import org.anarres.cpp.*;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class PropertiesPreprocessor {
    // Derived from ShaderProcessor.glslPreprocessSource, which is derived from GlShader from Canvas, licenced under LGPL
    public static String preprocessSource(String source, ShaderPackOptions shaderPackOptions, Iterable<StringPair> environmentDefines) {
        if (source.contains(PropertyCollectingListener.PROPERTY_MARKER)) {
            throw new RuntimeException("Some shader author is trying to exploit internal Iris implementation details, stop!");
        }

        List<String> booleanValues = getBooleanValues(shaderPackOptions);
        Map<String, String> stringValues = getStringValues(shaderPackOptions);

        try (Preprocessor pp = new Preprocessor()) {
            for (String value : booleanValues) {
                pp.addMacro(value);
            }

            for (StringPair envDefine : environmentDefines) {
                pp.addMacro(envDefine.getKey(), envDefine.getValue());
            }

            stringValues.forEach((name, value) -> {
                try {
                    pp.addMacro(name, value);
                } catch (LexerException e) {
                    e.printStackTrace();
                }
            });

            return process(pp, source);
        } catch (Exception e) {
            throw new RuntimeException("Unexpected error processing macros", e);
        }
    }

    public static String preprocessSource(String source, Iterable<StringPair> environmentDefines) {
        if (source.contains(PropertyCollectingListener.PROPERTY_MARKER)) {
            throw new RuntimeException("Some shader author is trying to exploit internal Iris implementation details, stop!");
        }

        Preprocessor preprocessor = new Preprocessor();

        try {
            for (StringPair envDefine : environmentDefines) {
                preprocessor.addMacro(envDefine.getKey(), envDefine.getValue());
            }
        } catch (LexerException e) {
            e.printStackTrace();
        }

        return process(preprocessor, source);
    }

    /**
     * Expands the environment macros inside a single value, such as a custom-uniform expression
     * taken from {@code shaders.properties}.
     *
     * <p>This port keeps the 1.16.5 {@link #process} behaviour for the properties file as a
     * whole: non-directive lines are emitted through {@code #warning IRIS_PASSTHROUGH} so that
     * layout keys are not substituted. Modern Oculus dropped that indirection and macro-expands
     * every property line, which is how {@code BIOME_*} / {@code CAT_*} reach expressions like
     * {@code if(in(biome, BIOME_SWAMP), 1, 0)}. Expanding the expression value itself gives the
     * same result for the only place those identifiers are used, without changing how option
     * names are handled elsewhere in the file.
     */
    public static String preprocessExpression(String source, Iterable<StringPair> environmentDefines) {
        try (Preprocessor preprocessor = new Preprocessor()) {
            for (StringPair envDefine : environmentDefines) {
                preprocessor.addMacro(envDefine.getKey(), envDefine.getValue());
            }

            preprocessor.addInput(new StringLexerSource(source + "\n", true));
            preprocessor.addFeature(Feature.KEEPCOMMENTS);

            StringBuilder builder = new StringBuilder();
            for (; ; ) {
                final Token tok = preprocessor.token();
                if (tok == null || tok.getType() == Token.EOF) break;
                builder.append(tok.getText());
            }

            return builder.toString();
        } catch (Exception e) {
            throw new RuntimeException("Failed to preprocess expression \"" + source + "\"", e);
        }
    }

    private static String process(Preprocessor preprocessor, String source) {
        preprocessor.setListener(new PropertiesCommentListener());
        PropertyCollectingListener listener = new PropertyCollectingListener();
        preprocessor.setListener(listener);

        // Not super efficient, but this removes trailing whitespace on lines, fixing an issue with whitespace after
        // line continuations (see PreprocessorTest#testWeirdPropertiesLineContinuation)
        // Required for Voyager Shader
        source = Arrays.stream(source.split("\\R")).map(String::trim)
                .map(line -> {
                    if (line.startsWith("#")) {
                        // In PropertyCollectingListener we suppress "unknown preprocessor directive errors" and
                        // assume the line to be a comment, since in .properties files `#` also functions as a comment
                        // marker.
                        return line;
                    } else {
                        // This is a hack to ensure that non-macro lines don't have any preprocessing applied...
                        // In properties files, we don't substitute #define values except on macro lines.
                        return "#warning IRIS_PASSTHROUGH " + line;
                    }
                }).collect(Collectors.joining("\n")) + "\n";

        preprocessor.addInput(new StringLexerSource(source, true));
        preprocessor.addFeature(Feature.KEEPCOMMENTS);

        final StringBuilder builder = new StringBuilder();

        try {
            for (; ; ) {
                final Token tok = preprocessor.token();
                if (tok == null) break;
                if (tok.getType() == Token.EOF) break;
                builder.append(tok.getText());
            }
        } catch (final Exception e) {
            Iris.logger.error("Properties pre-processing failed", e);
        }

        source = builder.toString();

        return listener.collectLines() + source;
    }

    private static List<String> getBooleanValues(ShaderPackOptions shaderPackOptions) {
        List<String> booleanValues = new ArrayList<>();

        shaderPackOptions.getOptionSet().getBooleanOptions().forEach((string, value) -> {
            boolean trueValue = shaderPackOptions.getOptionValues().getBooleanValueOrDefault(string);

            if (trueValue) {
                booleanValues.add(string);
            }
        });

        return booleanValues;
    }

    private static Map<String, String> getStringValues(ShaderPackOptions shaderPackOptions) {
        Map<String, String> stringValues = new HashMap<>();

        shaderPackOptions.getOptionSet().getStringOptions().forEach(
                (optionName, value) -> stringValues.put(optionName, shaderPackOptions.getOptionValues().getStringValueOrDefault(optionName)));

        return stringValues;
    }
}
