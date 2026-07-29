package io.github.douira.glsl_transformer.ast.query.match;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.query.Root;

public class AutoHintedMatcher<T> {
    public Matcher.Root pattern;

    public AutoHintedMatcher(String pattern, Matcher baseMatcher) {
        this.pattern = new Matcher.Root();
    }

    public void markClassWildcard(String key, ASTNode node) {
    }

    public void markIdentifierReplacement(String key) {
    }

    public boolean matchesExtract(T node) {
        return false;
    }

    public boolean matchesSpecialized(T node, Object... args) {
        return false;
    }

    public <V extends ASTNode> V getNodeMatch(String key, Class<V> clazz) {
        return null;
    }

    public ASTNode getNodeMatch(String key) {
        return null;
    }
}
