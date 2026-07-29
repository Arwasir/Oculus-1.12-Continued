package io.github.douira.glsl_transformer.ast.query.match;

import io.github.douira.glsl_transformer.ast.node.external_declaration.ExternalDeclaration;

public class Matcher {
    public static Matcher externalDeclarationPattern = new Matcher();
    public static Matcher expressionPattern = new Matcher();

    public Root getRoot() {
        return new Root();
    }

    public static class Root {
        public io.github.douira.glsl_transformer.ast.query.Root.NodeIndex nodeIndex = new io.github.douira.glsl_transformer.ast.query.Root.NodeIndex();
        public io.github.douira.glsl_transformer.ast.query.Root.IdentifierIndex identifierIndex = new io.github.douira.glsl_transformer.ast.query.Root.IdentifierIndex();
    }
}
