package io.github.douira.glsl_transformer.ast.node;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;

public class Version extends ASTNode {
    public int number;

    public static Version fromNumber(int number) {
        Version v = new Version();
        v.number = number;
        return v;
    }
}
