package io.github.douira.glsl_transformer.ast.query;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.query.match.AutoHintedMatcher;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

public class Root extends ASTNode {
    public final IdentifierIndex identifierIndex = new IdentifierIndex();
    public final NodeIndex nodeIndex = new NodeIndex();

    public void rename(String oldName, String newName) {
    }

    public boolean replaceExpressionMatches(ASTParser t, AutoHintedMatcher<?> matcher, String replacement) {
        return false;
    }

    public boolean replaceReferenceExpressions(ASTParser t, Stream<Identifier> stream, String replacement) {
        return false;
    }

    public void replaceReferenceExpressions(ASTParser t, String name, String replacement) {
    }

    public <T extends ASTNode> boolean process(Stream<T> stream, Consumer<T> action) {
        return false;
    }

    public <T extends ASTNode> boolean processMatches(ASTParser t, AutoHintedMatcher<T> matcher, Consumer<T> action) {
        return false;
    }

    public static void indexBuildSession(TranslationUnit tree, Runnable action) {
        action.run();
    }

    public static <T extends ASTNode> T indexNodes(Root root, java.util.function.Supplier<T> supplier) {
        return supplier.get();
    }

    public static class IdentifierIndex {
        public Stream<Identifier> getStream(String name) {
            return Stream.empty();
        }

        public List<Identifier> get(String name) {
            return Collections.emptyList();
        }

        public boolean has(String name) {
            return false;
        }

        public Stream<Identifier> prefixQueryFlat(String prefix) {
            return Stream.empty();
        }

        public void rename(String oldName, String newName) {
        }

        public <T extends ASTNode> Stream<T> getAncestors(String name, Class<T> ancestorClass) {
            return Stream.empty();
        }

        public Identifier getOne(String name) {
            return null;
        }
    }

    public static class NodeIndex {
        public <T extends ASTNode> List<T> get(Class<T> clazz) {
            return new ArrayList<>();
        }

        public <T extends ASTNode> T getOne(Class<T> clazz) {
            return null;
        }

        public <T extends ASTNode> Stream<T> getStream(Class<T> clazz) {
            return Stream.empty();
        }
    }
}
