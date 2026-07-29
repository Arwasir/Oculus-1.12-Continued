package io.github.douira.glsl_transformer.ast.node.external_declaration;

import io.github.douira.glsl_transformer.ast.node.type.specifier.FunctionPrototype;

public class FunctionDefinition extends ExternalDeclaration {
    public FunctionPrototype getFunctionPrototype() {
        return new FunctionPrototype();
    }
}
