package io.github.douira.glsl_transformer.util;

import java.util.HashMap;

public class LRUCache<K, V> extends HashMap<K, V> {
    private final int maxSize;

    public LRUCache(int maxSize) {
        this.maxSize = maxSize;
    }
}
