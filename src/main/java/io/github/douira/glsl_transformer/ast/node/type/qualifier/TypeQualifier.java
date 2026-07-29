package io.github.douira.glsl_transformer.ast.node.type.qualifier;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;

import java.util.ArrayList;
import java.util.List;

public class TypeQualifier extends ASTNode {
    private List<TypeQualifierPart> parts = new ArrayList<>();

    public List<TypeQualifierPart> getChildren() {
        return new ArrayList<>();
    }

    public List<TypeQualifierPart> getParts() {
        return parts;
    }
}
