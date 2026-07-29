package io.github.douira.glsl_transformer.ast.node.expression.unary;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.expression.Expression;

import java.util.stream.Stream;

public class FunctionCallExpression extends Expression {
    public FunctionCallExpression() {
    }

    public FunctionCallExpression(Identifier name, Stream<Expression> arguments) {
    }
}
