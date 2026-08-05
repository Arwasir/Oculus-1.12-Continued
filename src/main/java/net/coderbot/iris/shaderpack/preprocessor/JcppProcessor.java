package net.coderbot.iris.shaderpack.preprocessor;

import net.coderbot.iris.shaderpack.StringPair;
import org.anarres.cpp.*;

public class JcppProcessor {
    // Derived from GlShader from Canvas, licenced under LGPL
    public static String glslPreprocessSource(String source, Iterable<StringPair> environmentDefines) {
        if (source.contains(GlslCollectingListener.VERSION_MARKER)
                || source.contains(GlslCollectingListener.EXTENSION_MARKER)) {
            throw new RuntimeException("Some shader author is trying to exploit internal Iris implementation details, stop!");
        }

        source = source.replace("#version", GlslCollectingListener.VERSION_MARKER);
        source = source.replace("#extension", GlslCollectingListener.EXTENSION_MARKER);

        GlslCollectingListener listener = new GlslCollectingListener();

        @SuppressWarnings("resource") final Preprocessor pp = new Preprocessor();

        try {
            for (StringPair envDefine : environmentDefines) {
                pp.addMacro(envDefine.getKey(), envDefine.getValue());
            }
        } catch (LexerException e) {
            throw new RuntimeException("Unexpected LexerException processing macros", e);
        }

        pp.setListener(listener);
        pp.addInput(new StringLexerSource(source, true));
        pp.addFeature(Feature.KEEPCOMMENTS);

        final StringBuilder builder = new StringBuilder();
        int tokenCount = 0;

        try {
            for (; ; ) {
                final Token tok = pp.token();
                if (tok == null) break;
                if (tok.getType() == Token.EOF) break;
                builder.append(tok.getText());
                tokenCount++;
            }
        } catch (final Exception e) {
            throw new RuntimeException("GLSL source pre-processing failed after " + tokenCount + " tokens", e);
        }

        builder.append("\n");

        String collectedLines = listener.collectLines();
        String result = collectedLines + builder;
        org.apache.logging.log4j.LogManager.getLogger("Oculus").info("JCPP result: " + tokenCount + " tokens, collectedLines=" + collectedLines.length() + " chars, total=" + result.length() + " chars");

        return result;
    }
}
