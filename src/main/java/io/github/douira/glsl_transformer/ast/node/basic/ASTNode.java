package io.github.douira.glsl_transformer.ast.node.basic;

import io.github.douira.glsl_transformer.ast.transform.ASTParser;

public abstract class ASTNode {
    private ASTNode parent;

    public void detachAndDelete() {
    }

    public ASTNode getParent() {
        return parent;
    }

    public <T extends ASTNode> T getAncestor(Class<T> clazz) {
        return null;
    }

    public ASTNode cloneInto(ASTNode root) {
        return this;
    }

    public void replaceByAndDelete(ASTNode other) {
    }

    public void detach() {
    }
}
