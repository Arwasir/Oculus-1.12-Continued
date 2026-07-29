package io.github.douira.glsl_transformer.ast.node.type.specifier;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.declaration.FunctionParameter;

import java.util.ArrayList;
import java.util.List;

public class FunctionPrototype extends TypeSpecifier {
    public Identifier getName() {
        return new Identifier();
    }

    public List<FunctionParameter> getChildren() {
        return new ArrayList<>();
    }
}
