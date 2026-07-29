package io.github.douira.glsl_transformer.ast.node.declaration;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.node.type.specifier.TypeSpecifier;

public class FunctionParameter extends ASTNode {
    public Identifier getName() {
        return new Identifier();
    }

    public TypeSpecifier getType() {
        return new TypeSpecifier();
    }
}
