package io.github.douira.glsl_transformer.ast.node.type.qualifier;

public class StorageQualifier extends TypeQualifierPart {
    public enum StorageType {
        IN,
        OUT,
        CONST,
        VARYING,
        ATTRIBUTE,
        UNIFORM,
        UNDEFINED
    }

    public StorageType storageType = StorageType.UNDEFINED;
}
