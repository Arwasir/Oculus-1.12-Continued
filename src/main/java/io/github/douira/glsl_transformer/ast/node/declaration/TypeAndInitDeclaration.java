package io.github.douira.glsl_transformer.ast.node.declaration;

import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.node.type.specifier.TypeSpecifier;

import java.util.ArrayList;
import java.util.List;

public class TypeAndInitDeclaration extends ASTNode {
    private TypeSpecifier typeSpecifier;
    private List<DeclarationMember> members = new ArrayList<>();

    public TypeSpecifier getType() {
        return typeSpecifier != null ? typeSpecifier : new TypeSpecifier();
    }

    public List<DeclarationMember> getMembers() {
        return members;
    }
}
