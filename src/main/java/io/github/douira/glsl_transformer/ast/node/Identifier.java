package io.github.douira.glsl_transformer.ast.node;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;

public class Identifier extends ASTNode {
    private String name;

    public Identifier() {
    }

    public Identifier(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public <T extends ASTNode> T getAncestor(Class<T> clazz) {
        return null;
    }
}
