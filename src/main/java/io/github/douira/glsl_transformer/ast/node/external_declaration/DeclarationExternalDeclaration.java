package io.github.douira.glsl_transformer.ast.node.external_declaration;

import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;

public class DeclarationExternalDeclaration extends ExternalDeclaration {
    public TypeAndInitDeclaration getDeclaration() {
        return new TypeAndInitDeclaration();
    }
}
