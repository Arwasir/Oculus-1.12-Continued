package io.github.douira.glsl_transformer.ast.node.expression;

import io.github.douira.glsl_transformer.util.Type;

public class LiteralExpression extends Expression {
    private Object value;

    public static LiteralExpression getDefaultValue(Type type) {
        return new LiteralExpression();
    }
}
