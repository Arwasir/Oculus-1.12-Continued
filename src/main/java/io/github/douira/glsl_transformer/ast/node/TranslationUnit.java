package io.github.douira.glsl_transformer.ast.node;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.node.statement.Statement;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;

public class TranslationUnit extends ASTNode {
    private Root root;

    public Root getRoot() {
        if (root == null) root = new Root();
        return root;
    }

    public VersionStatement getVersionStatement() {
        return new VersionStatement();
    }

    public void injectNode(ASTInjectionPoint point, ASTNode node) {
    }

    public void parseAndInjectNode(ASTParser t, ASTInjectionPoint point, String node) {
    }

    public void parseAndInjectNodes(ASTParser t, ASTInjectionPoint point, String... nodes) {
    }

    public void prependMain(ASTParser t, String... statements) {
    }

    public void prependMain(Statement statement) {
    }

    public void appendMain(Statement statement) {
    }

    public static class VersionStatement {
        public Profile profile;
        public Version version = new Version();

        public static class Version {
            public int number = 120;

            public static Version fromNumber(int number) {
                Version v = new Version();
                v.number = number;
                return v;
            }
        }
    }
}
