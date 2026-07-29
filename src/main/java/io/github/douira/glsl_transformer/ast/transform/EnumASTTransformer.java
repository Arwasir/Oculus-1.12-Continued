package io.github.douira.glsl_transformer.ast.transform;

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.Version;
import io.github.douira.glsl_transformer.ast.print.PrintType;
import io.github.douira.glsl_transformer.job_parameter.JobParameters;
import io.github.douira.glsl_transformer.cst.token_filter.TokenFilter;
import oculus.org.antlr.v4.runtime.RecognitionException;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;

public class EnumASTTransformer<P extends JobParameters, E extends Enum<E>> extends ASTParser {
    private BiConsumer<Map<E, TranslationUnit>, P> transformation;
    private TokenFilter<P> parseTokenFilter;
    private PrintType printType;
    public LexerProxy lexer = new LexerProxy();

    public EnumASTTransformer(Class<E> enumClass) {
    }

    public void setTransformation(BiConsumer<Map<E, TranslationUnit>, P> transformation) {
        this.transformation = transformation;
    }

    public void setParseTokenFilter(TokenFilter<P> filter) {
        this.parseTokenFilter = filter;
    }

    public void setPrintType(PrintType printType) {
        this.printType = printType;
    }

    public Map<E, String> transform(EnumMap<E, String> inputs, P parameters) {
        Map<E, String> result = new EnumMap<>(inputs.keySet().iterator().next().getDeclaringClass());
        for (E key : inputs.keySet()) {
            result.put(key, inputs.get(key));
        }
        return result;
    }

    public TranslationUnit parseTranslationUnit(String input) throws RecognitionException {
        return new TranslationUnit();
    }

    public LexerProxy getLexer() {
        return lexer;
    }

    public static class LexerProxy {
        public Version version;
    }
}
