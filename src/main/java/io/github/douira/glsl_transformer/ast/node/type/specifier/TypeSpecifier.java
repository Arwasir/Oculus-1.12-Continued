package io.github.douira.glsl_transformer.ast.node.type.specifier;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.TypeQualifier;

public class TypeSpecifier extends ASTNode {
    private TypeQualifier typeQualifier;

    public TypeQualifier getTypeQualifier() {
        return typeQualifier;
    }
}
