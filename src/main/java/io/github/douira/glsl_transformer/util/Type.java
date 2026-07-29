package io.github.douira.glsl_transformer.util;

public class Type {
    public static final Type F32VEC3 = new Type("vec3", 3, true, false);
    public static final Type F32VEC4 = new Type("vec4", 4, true, false);
    public static final Type F32VEC2 = new Type("vec2", 2, true, false);
    public static final Type F32 = new Type("float", 1, false, false);
    public static final Type F32MAT4 = new Type("mat4", 4, false, true);

    private final String name;
    private final int dimension;
    private final boolean vector;
    private final boolean matrix;

    public Type(String name, int dimension, boolean vector, boolean matrix) {
        this.name = name;
        this.dimension = dimension;
        this.vector = vector;
        this.matrix = matrix;
    }

    public boolean isScalar() {
        return dimension == 1 && !vector && !matrix;
    }

    public String getMostCompactName() {
        return name;
    }

    public int getDimension() {
        return dimension;
    }

    public boolean isVector() {
        return vector;
    }

    public int[] getDimensions() {
        return new int[]{dimension};
    }
}
