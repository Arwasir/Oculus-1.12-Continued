package io.github.douira.glsl_transformer.ast.node.declaration;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;

public class DeclarationMember extends ASTNode {
    public Identifier getName() {
        return new Identifier();
    }
}
