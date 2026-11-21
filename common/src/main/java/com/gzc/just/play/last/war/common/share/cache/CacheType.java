package com.gzc.just.play.last.war.common.share.cache;

/** 缓存类型枚举。 */
public enum CacheType {
    REDIS("Redis"), CAFFEINE("Caffeine");

    private final String name;

    CacheType(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }
}
