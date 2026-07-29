package io.github.douira.glsl_transformer.ast.transform;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.node.external_declaration.ExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.statement.Statement;
import io.github.douira.glsl_transformer.ast.query.Root;

import java.util.stream.Stream;

public class Template<T extends ASTNode> {
    private Root sourceRoot;

    public static <T extends ExternalDeclaration> Template<T> withExternalDeclaration(String pattern) {
        return new Template<>();
    }

    public static <T extends Statement> Template<T> withStatement(String pattern) {
        return new Template<>();
    }

    public Root getSourceRoot() {
        if (sourceRoot == null) sourceRoot = new Root();
        return sourceRoot;
    }

    public void markLocalReplacement(ASTNode node) {
    }

    public void markLocalReplacement(String key, Class<? extends ASTNode> clazz) {
    }

    public void markIdentifierReplacement(String key) {
    }

    public T getInstanceFor(Root root, Object... args) {
        return null;
    }
}
